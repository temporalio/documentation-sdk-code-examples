import { TestWorkflowEnvironment } from '@temporalio/testing';
import { Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { randomUUID } from 'crypto';
import { DataRecord, TASK_QUEUE } from '../design-patterns/batch-iterator/shared';
import { batchIteratorWorkflow } from '../design-patterns/batch-iterator/workflows';

const ids = (count: number) => Array.from({ length: count }, (_, i) => `record-${i}`);

describe('Batch Iterator design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
  });

  after(async () => {
    await testEnv?.teardown();
  });

  async function runBatch(count: number) {
    const records: DataRecord[] = ids(count).map((id) => ({ id }));
    const fetchedOffsets: number[] = [];
    const processed: string[] = [];
    const worker = await Worker.create({
      connection: testEnv.nativeConnection,
      taskQueue: TASK_QUEUE,
      workflowsPath: require.resolve('../design-patterns/batch-iterator/workflows'),
      activities: {
        async fetchPage(offset: number, limit: number) {
          fetchedOffsets.push(offset);
          return records.slice(offset, offset + limit);
        },
        async processRecord(record: DataRecord) {
          processed.push(record.id);
        },
      },
    });
    const total = await worker.runUntil(
      testEnv.client.workflow.execute(batchIteratorWorkflow, {
        taskQueue: TASK_QUEUE,
        workflowId: `batch-iterator-ts-${randomUUID()}`,
      }),
    );
    return { total, fetchedOffsets, processed };
  }

  it('processes one page per run until a short page', async () => {
    const { total, fetchedOffsets, processed } = await runBatch(250);
    assert.equal(total, 250);
    // Each run fetched one page, at the offset the previous run passed to Continue-As-New.
    assert.deepEqual(fetchedOffsets, [0, 100, 200]);
    // Every record was processed exactly once, in order.
    assert.deepEqual(processed, ids(250));
  });

  it('stops on an empty page when the count is a multiple of the page size', async () => {
    const { total, fetchedOffsets, processed } = await runBatch(200);
    assert.equal(total, 200);
    // The third run fetched an empty page and returned instead of continuing.
    assert.deepEqual(fetchedOffsets, [0, 100, 200]);
    assert.deepEqual(processed, ids(200));
  });
});
