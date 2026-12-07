// @@@SNIPSTART typescript-pattern-continue-as-new-suggested
import { continueAsNew, workflowInfo, proxyActivities } from '@temporalio/workflow';
import type * as activities from './activities';
import { BATCH_SIZE } from './shared';

const { fetchBatch, process } = proxyActivities<typeof activities>({
  startToCloseTimeout: '1 minute',
});

export async function dataProcessorWithSuggestionWorkflow(cursor: string, totalProcessed: number = 0): Promise<number> {
  for (;;) {
    const batch = await fetchBatch(cursor, BATCH_SIZE);

    for (const record of batch) {
      await process(record);
      totalProcessed++;
      cursor = record.id;

      // Check if history is getting large
      if (workflowInfo().continueAsNewSuggested) {
        await continueAsNew<typeof dataProcessorWithSuggestionWorkflow>(cursor, totalProcessed);
      }
    }

    if (batch.length < BATCH_SIZE) {
      // No more data to process
      return totalProcessed;
    }
  }
}
// @@@SNIPEND
