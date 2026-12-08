// @@@SNIPSTART typescript-pattern-activity-dependency-injection-worker
import { NativeConnection, Worker } from '@temporalio/worker';
import { createActivities } from './activities';
import { InMemoryDB, InMemoryEmailClient } from './clients';

export async function createWorker(
  connection: NativeConnection,
  activities: ReturnType<typeof createActivities>,
): Promise<Worker> {
  return Worker.create({
    connection,
    taskQueue: 'payment',
    workflowsPath: require.resolve('./workflows'),
    activities,
  });
}

async function run() {
  // Initialize dependencies at Worker startup
  const db = new InMemoryDB();
  const emailClient = new InMemoryEmailClient();

  const connection = await NativeConnection.connect({ address: 'localhost:7233' });
  // Inject dependencies through the factory function
  const worker = await createWorker(connection, createActivities(db, emailClient));

  await worker.run();
}

if (require.main === module) {
  run().catch((err) => {
    console.error(err);
    process.exit(1);
  });
}
// @@@SNIPEND
