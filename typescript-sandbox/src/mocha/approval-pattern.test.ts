import { TestWorkflowEnvironment } from '@temporalio/testing';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { approvalWorkflow, getStatusQuery } from '../design-patterns/approval/approval-workflow';
import { escalatingApprovalWorkflow } from '../design-patterns/approval/escalating-workflow';
import { multiLevelApprovalWorkflow } from '../design-patterns/approval/multi-level-workflow';
import type { ApprovalData, MultiLevelApprovalData } from '../design-patterns/approval/types';

const HOUR = 60 * 60 * 1000;
const approval = (approver = 'alice'): ApprovalData => ({ approver, decision: 'APPROVED', comments: '', timestamp: 0 });
const level = (
  l: MultiLevelApprovalData['level'],
  decision = 'APPROVED',
  approver = 'alice',
): MultiLevelApprovalData => ({
  level: l,
  approver,
  decision,
  comments: '',
});

describe('Approval design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let escalationEmails = 0;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createTimeSkipping();
  });

  after(async () => {
    await testEnv?.teardown();
  });

  // Each file defines a submitApprovalSignal, so each gets its own Worker and Task Queue.
  async function withWorker<T>(file: string, fn: (taskQueue: string) => Promise<T>): Promise<T> {
    const taskQueue = `approval-${file}`;
    const worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue,
      workflowsPath: require.resolve(`../design-patterns/approval/${file}`),
      activities: {
        async sendEscalationEmail() {
          escalationEmails++;
        },
      },
    });
    return worker.runUntil(fn(taskQueue));
  }

  let n = 0;
  const id = () => `approval-ts-${++n}`;

  it('approves before the timeout', async () => {
    await withWorker('approval-workflow', async (taskQueue) => {
      const handle = await testEnv.client.workflow.start(approvalWorkflow, {
        workflowId: id(),
        taskQueue,
        args: ['req-1', HOUR],
      });
      await testEnv.sleep('10 minutes');
      await handle.signal('submitApproval', approval());
      assert.equal(await handle.result(), 'Request req-1 APPROVED by alice');
      assert.equal(await handle.query(getStatusQuery), 'APPROVED');
    });
  });

  it('times out without an approval', async () => {
    await withWorker('approval-workflow', async (taskQueue) => {
      const handle = await testEnv.client.workflow.start(approvalWorkflow, {
        workflowId: id(),
        taskQueue,
        args: ['req-2', HOUR],
      });
      assert.equal(await handle.result(), 'Request req-2 timed out');
      assert.equal(await handle.query(getStatusQuery), 'TIMEOUT');
    });
  });

  for (const [name, signals, expected] of [
    ['approves through every level', [level('L1'), level('L2'), level('L3')], 'Fully approved through all levels'],
    ['stops at a rejection', [level('L1'), level('L2', 'REJECTED', 'bob')], 'Rejected at L2 by bob'],
    ['times out at the missing level', [level('L1'), level('L2')], 'Timeout at L3'],
  ] as const) {
    it(`multi-level ${name}`, async () => {
      await withWorker('multi-level-workflow', async (taskQueue) => {
        const handle = await testEnv.client.workflow.start(multiLevelApprovalWorkflow, {
          workflowId: id(),
          taskQueue,
          args: ['req', HOUR],
        });
        for (const s of signals) await handle.signal('submitApproval', s);
        assert.equal(await handle.result(), expected);
      });
    });
  }

  it('does not escalate an approval in time', async () => {
    escalationEmails = 0;
    await withWorker('escalating-workflow', async (taskQueue) => {
      const handle = await testEnv.client.workflow.start(escalatingApprovalWorkflow, {
        workflowId: id(),
        taskQueue,
        args: ['req', HOUR],
      });
      await handle.signal('submitApproval', approval());
      assert.equal(await handle.result(), 'APPROVED by alice');
    });
    assert.equal(escalationEmails, 0);
  });

  it('escalates a late approval', async () => {
    escalationEmails = 0;
    await withWorker('escalating-workflow', async (taskQueue) => {
      const handle = await testEnv.client.workflow.start(escalatingApprovalWorkflow, {
        workflowId: id(),
        taskQueue,
        args: ['req', HOUR],
      });
      await testEnv.sleep('2 hours');
      await handle.signal('submitApproval', approval('manager'));
      assert.equal(await handle.result(), 'APPROVED by manager (escalated)');
    });
    assert.equal(escalationEmails, 1);
  });

  it('auto-rejects when the escalation times out', async () => {
    escalationEmails = 0;
    await withWorker('escalating-workflow', async (taskQueue) => {
      const result = await testEnv.client.workflow.execute(escalatingApprovalWorkflow, {
        workflowId: id(),
        taskQueue,
        args: ['req', HOUR],
      });
      assert.equal(result, 'Escalation timeout - auto-rejected');
    });
    assert.equal(escalationEmails, 1);
  });
});
