// @@@SNIPSTART typescript-pattern-worker-specific-taskqueue-workflow
import { ActivityFailure, log, proxyActivities } from '@temporalio/workflow';
import type { StoreActivities } from './activities';

const MAX_ATTEMPTS = 5;

export async function fileProcessingWorkflow(source: string, destination: string): Promise<void> {
  // Retry the whole sequence, so a failed host is replaced by whichever
  // Worker picks up the next download.
  for (let attempt = 1; ; attempt++) {
    try {
      await processFile(source, destination);
      return;
    } catch (err) {
      if (!(err instanceof ActivityFailure) || attempt === MAX_ATTEMPTS) throw err;
      log.warn(`Attempt ${attempt} failed, retrying on another host`);
    }
  }
}

async function processFile(source: string, destination: string): Promise<void> {
  // @@@SNIPSTART typescript-pattern-worker-specific-taskqueue-switch
  const { download } = proxyActivities<StoreActivities>({
    startToCloseTimeout: '20s',
  });

  const downloaded = await download(source);

  const hostSpecificActivities = proxyActivities<StoreActivities>({
    taskQueue: downloaded.hostTaskQueue,
    scheduleToStartTimeout: '10s',
    startToCloseTimeout: '20s',
  });

  const processed = await hostSpecificActivities.process(downloaded.fileName);
  await hostSpecificActivities.upload(processed, destination);
  // @@@SNIPEND typescript-pattern-worker-specific-taskqueue-switch
}
// @@@SNIPEND typescript-pattern-worker-specific-taskqueue-workflow
