// @@@SNIPSTART typescript-pattern-worker-specific-taskqueue-worker
import { NativeConnection, Worker } from '@temporalio/worker';
import { randomUUID } from 'crypto';
import os from 'os';
import { createActivities } from './activities';
import { DEFAULT_TASK_QUEUE } from './shared';

export async function createWorkers(connection: NativeConnection, hostTaskQueue: string): Promise<[Worker, Worker]> {
  const activities = await createActivities(hostTaskQueue);

  const defaultWorker = await Worker.create({
    connection,
    workflowsPath: require.resolve('./workflows'),
    activities,
    taskQueue: DEFAULT_TASK_QUEUE,
  });

  const hostWorker = await Worker.create({
    connection,
    activities,
    taskQueue: hostTaskQueue,
  });

  return [defaultWorker, hostWorker];
}

async function run() {
  const connection = await NativeConnection.connect({ address: 'localhost:7233' });
  const hostTaskQueue = `FileProcessing-${os.hostname()}-${randomUUID()}`;
  const [defaultWorker, hostWorker] = await createWorkers(connection, hostTaskQueue);

  await Promise.all([defaultWorker.run(), hostWorker.run()]);
}

if (require.main === module) {
  run().catch((err) => {
    console.error(err);
    process.exit(1);
  });
}
// @@@SNIPEND
