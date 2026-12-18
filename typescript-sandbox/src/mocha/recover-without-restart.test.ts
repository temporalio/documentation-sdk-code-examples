import { TestWorkflowEnvironment } from '@temporalio/testing';
import { WorkflowHandle } from '@temporalio/client';
import { defineSearchAttributeKey } from '@temporalio/common';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import * as activities from '../guides/recover-without-restart/activities';
import { getStateQuery, homeLoanWorkflow, retrySignal } from '../guides/recover-without-restart/workflows';
import type { LoanApplication, LoanStatus } from '../guides/recover-without-restart/models';

const taskQueue = 'recoverable-activity';
const LoanStatusKey = defineSearchAttributeKey('LoanStatus', 'KEYWORD');
const FailedActivityKey = defineSearchAttributeKey('FailedActivity', 'KEYWORD');

const cleanApplication: LoanApplication = {
  applicationId: 'LOAN-001',
  applicantName: 'Alice Johnson',
  ssn: '123-45-6789',
  employerName: 'Acme Corp',
  annualIncome: 120000,
  propertyAddress: '123 Oak St, Springfield',
  propertyId: 'PROP-001',
  loanAmount: 350000,
  downPayment: 70000,
};

const allActivities = [
  'verifyIncome',
  'runCreditCheck',
  'orderAppraisal',
  'performTitleSearch',
  'underwrite',
  'closeLoan',
];

describe('Recover without restart guide', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  let worker: Worker;
  let running: Promise<void>;
  let n = 0;

  before(async () => {
    // The Workflow upserts LoanStatus and FailedActivity, so the server must know them.
    testEnv = await TestWorkflowEnvironment.createLocal({
      server: {
        extraArgs: ['--search-attribute', 'LoanStatus=Keyword', '--search-attribute', 'FailedActivity=Keyword'],
      },
    });
    worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue,
      workflowsPath: require.resolve('../guides/recover-without-restart/workflows'),
      activities,
    });
    running = worker.run();
  });

  after(async () => {
    worker?.shutdown();
    await running;
    await testEnv?.teardown();
  });

  function start(application: Partial<LoanApplication>) {
    const app = { ...cleanApplication, ...application, applicationId: `LOAN-TS-${++n}` };
    return testEnv.client.workflow.start(homeLoanWorkflow, {
      taskQueue,
      workflowId: app.applicationId,
      args: [app],
      typedSearchAttributes: [
        { key: LoanStatusKey, value: 'STARTED' },
        { key: FailedActivityKey, value: '' },
      ],
    });
  }

  async function waitForPause(handle: WorkflowHandle, failedActivity: string): Promise<void> {
    const deadline = Date.now() + 10_000;
    for (;;) {
      const state = await handle.query(getStateQuery);
      if (state.status === ('PENDING_FIX' as LoanStatus) && state.failedActivity === failedActivity) return;
      if (Date.now() > deadline) throw new Error(`timed out waiting for a pause at ${failedActivity}`);
      await new Promise((resolve) => setTimeout(resolve, 100));
    }
  }

  it('closes a clean application without pausing', async () => {
    const handle = await start({});
    const result = await handle.result();
    assert.equal(result.status, 'CLOSED');
    assert.deepEqual(result.completedActivities, allActivities);
    assert.deepEqual(result.fixHistory, []);
  });

  it('pauses on a bad SSN, advertises it, and resumes after a fix', async () => {
    const handle = await start({ ssn: '000-00-0000' });
    await waitForPause(handle, 'runCreditCheck');

    const state = await handle.query(getStateQuery);
    assert.deepEqual(state.completedActivities, ['verifyIncome']);
    const { searchAttributes } = await handle.describe();
    assert.deepEqual(searchAttributes.LoanStatus, ['PENDING_FIX']);
    assert.deepEqual(searchAttributes.FailedActivity, ['runCreditCheck']);

    await handle.signal(retrySignal, { key: 'ssn', value: '222-33-4444', id: 'fix-1' });
    // A redelivered Signal with the same id is dropped.
    await handle.signal(retrySignal, { key: 'ssn', value: '222-33-4444', id: 'fix-1' });

    const result = await handle.result();
    assert.equal(result.status, 'CLOSED');
    assert.deepEqual(result.completedActivities, allActivities);
    assert.equal(result.fixHistory.length, 1);
    assert.equal(result.fixHistory[0].oldValue, '000-00-0000');
    assert.equal(result.application.ssn, '222-33-4444');
  });

  it('takes one correction per blocked Activity in a multi-issue application', async () => {
    const handle = await start({
      ssn: '000-00-0000',
      employerName: 'UNKNOWN_EMPLOYER',
      annualIncome: 40000,
      propertyAddress: 'INVALID_ADDRESS',
      loanAmount: 600000,
      downPayment: 5000,
    });

    const fixes: [string, 'employerName' | 'ssn' | 'propertyAddress' | 'downPayment', string][] = [
      ['verifyIncome', 'employerName', 'Acme Corp'],
      ['runCreditCheck', 'ssn', '111-22-3333'],
      ['orderAppraisal', 'propertyAddress', '9 Main St'],
      ['underwrite', 'downPayment', '450000'],
    ];
    for (const [activity, key, value] of fixes) {
      await waitForPause(handle, activity);
      await handle.signal(retrySignal, { key, value });
    }

    const result = await handle.result();
    assert.equal(result.status, 'CLOSED');
    assert.deepEqual(
      result.fixHistory.map((f) => f.activity),
      fixes.map(([activity]) => activity),
    );
    assert.equal(result.application.downPayment, 450000);
  });
});
