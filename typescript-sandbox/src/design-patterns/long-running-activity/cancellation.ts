// @@@SNIPSTART typescript-pattern-long-running-activity-cancellation
import { heartbeat, activityInfo, Context } from '@temporalio/activity';
import { CancelledFailure } from '@temporalio/common';
import { createReadStream } from 'fs';
import { createInterface } from 'readline';
import { cleanupResources, processLine } from './work';

export async function processLargeFile(filePath: string): Promise<void> {
  const startLine = activityInfo().heartbeatDetails ?? 0;

  const rl = createInterface({
    input: createReadStream(filePath),
  });

  let currentLine = 0;
  try {
    for await (const line of rl) {
      if (currentLine < startLine) {
        currentLine++;
        continue;
      }

      heartbeat(currentLine);
      // heartbeat() doesn't throw. Check for cancellation, which arrives with a heartbeat response.
      Context.current().cancellationSignal.throwIfAborted();
      processLine(line);
      currentLine++;
    }
  } catch (err) {
    if (err instanceof CancelledFailure) {
      cleanupResources();
    }
    throw err;
  }
}
// @@@SNIPEND
