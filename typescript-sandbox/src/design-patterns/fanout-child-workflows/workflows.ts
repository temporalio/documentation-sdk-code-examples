// @@@SNIPSTART typescript-pattern-fanout-child-workflows-workflow
import { executeChild, proxyActivities, workflowInfo } from '@temporalio/workflow';
import type * as activities from './activities';
import { TASK_QUEUE, CHUNK_SIZE } from './shared';

const { processRecord } = proxyActivities<typeof activities>({
  startToCloseTimeout: '10 seconds',
});

export async function fanOutWorkflow(totalRecords: number, chunkSize: number = CHUNK_SIZE): Promise<number> {
  const children: Promise<number>[] = [];

  for (let offset = 0; offset < totalRecords; offset += chunkSize) {
    const length = Math.min(chunkSize, totalRecords - offset);
    children.push(
      executeChild(recordBatchWorkflow, {
        args: [offset, length],
        taskQueue: TASK_QUEUE,
        workflowId: `${workflowInfo().workflowId}/batch-${offset}`,
      }),
    );
  }

  const results = await Promise.all(children);
  return results.reduce((sum, n) => sum + n, 0);
}

export async function recordBatchWorkflow(offset: number, length: number): Promise<number> {
  let processed = 0;
  for (let i = offset; i < offset + length; i++) {
    await processRecord(i);
    processed++;
  }
  return processed;
}
// @@@SNIPEND
