// @@@SNIPSTART typescript-pattern-worker-specific-taskqueue-activities
import { ApplicationFailure } from '@temporalio/activity';
import { randomUUID } from 'crypto';
import { copyFile, mkdtemp, readFile, writeFile } from 'fs/promises';
import os from 'os';
import path from 'path';
import type { TaskQueueFileNamePair } from './shared';

// The host-specific Task Queue name is captured by closure when the Worker
// creates the Activities at startup.
export async function createActivities(hostSpecificTaskQueue: string) {
  // Stands in for this host's local disk.
  const localDir = await mkdtemp(path.join(os.tmpdir(), 'file-processing-'));

  function requireLocal(fileName: string): void {
    if (path.dirname(fileName) !== localDir) {
      throw ApplicationFailure.nonRetryable(`${fileName} is not on this host`, 'FileNotOnHost');
    }
  }

  return {
    async download(source: string): Promise<TaskQueueFileNamePair> {
      // A unique name, so concurrent Workflows don't overwrite each other's files.
      const localFile = path.join(localDir, `${randomUUID()}-${path.basename(source)}`);
      await copyFile(source, localFile);
      return {
        hostTaskQueue: hostSpecificTaskQueue,
        fileName: localFile,
      };
    },

    async process(fileName: string): Promise<string> {
      requireLocal(fileName);
      const processed = `${fileName}.processed`;
      await writeFile(processed, (await readFile(fileName, 'utf8')).toUpperCase());
      return processed;
    },

    async upload(fileName: string, destination: string): Promise<void> {
      requireLocal(fileName);
      await copyFile(fileName, destination);
    },
  };
}

export type StoreActivities = Awaited<ReturnType<typeof createActivities>>;
// @@@SNIPEND
