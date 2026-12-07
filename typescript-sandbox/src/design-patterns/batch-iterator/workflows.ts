// @@@SNIPSTART typescript-pattern-batch-iterator-workflow
import { continueAsNew, log, proxyActivities } from '@temporalio/workflow';
import type * as activities from './activities';
import { PAGE_SIZE } from './shared';

const { fetchPage, processRecord } = proxyActivities<typeof activities>({
  startToCloseTimeout: '10 seconds',
});

export async function batchIteratorWorkflow(offset: number = 0, totalProcessed: number = 0): Promise<number> {
  const page = await fetchPage(offset, PAGE_SIZE);

  for (const record of page) {
    await processRecord(record);
    totalProcessed++;
  }

  log.info(`Processed page at offset ${offset} (${page.length} records, running total: ${totalProcessed})`);

  if (page.length === PAGE_SIZE) {
    await continueAsNew<typeof batchIteratorWorkflow>(offset + PAGE_SIZE, totalProcessed);
  }

  return totalProcessed;
}
// @@@SNIPEND
