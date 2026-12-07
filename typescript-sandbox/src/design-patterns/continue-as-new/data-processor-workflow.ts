// @@@SNIPSTART typescript-pattern-continue-as-new-batch
import { continueAsNew, proxyActivities } from '@temporalio/workflow';
import type * as activities from './activities';
import { BATCH_SIZE } from './shared';

const { fetchBatch, process } = proxyActivities<typeof activities>({
  startToCloseTimeout: '1 minute',
});

export async function dataProcessorWorkflow(cursor: string, totalProcessed: number = 0): Promise<number> {
  const batch = await fetchBatch(cursor, BATCH_SIZE);

  for (const record of batch) {
    await process(record);
    totalProcessed++;
    cursor = record.id;
  }

  if (batch.length === BATCH_SIZE) {
    // More data to process - continue as new with updated state
    await continueAsNew<typeof dataProcessorWorkflow>(cursor, totalProcessed);
  }
  // Otherwise complete normally
  return totalProcessed;
}
// @@@SNIPEND
