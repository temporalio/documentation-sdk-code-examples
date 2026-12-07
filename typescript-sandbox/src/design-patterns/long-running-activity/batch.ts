// @@@SNIPSTART typescript-pattern-long-running-activity-batch
import { heartbeat, activityInfo } from '@temporalio/activity';
import { processItem } from './work';

interface ProgressState {
  processedCount: number;
  failedCount: number;
  lastProcessedId: string;
}

export interface BatchResult {
  processedCount: number;
  failedCount: number;
}

export async function processBatch(itemIds: string[]): Promise<BatchResult> {
  const saved: ProgressState = activityInfo().heartbeatDetails ?? {
    processedCount: 0,
    failedCount: 0,
    lastProcessedId: '',
  };

  const startIndex = saved.lastProcessedId ? itemIds.indexOf(saved.lastProcessedId) + 1 : 0;

  const progress = { ...saved };

  for (let i = startIndex; i < itemIds.length; i++) {
    const itemId = itemIds[i];

    try {
      await processItem(itemId);
      progress.processedCount++;
    } catch {
      progress.failedCount++;
    }

    progress.lastProcessedId = itemId;
    heartbeat(progress);
  }

  return { processedCount: progress.processedCount, failedCount: progress.failedCount };
}
// @@@SNIPEND
