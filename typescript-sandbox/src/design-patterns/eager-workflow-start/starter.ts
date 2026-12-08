// @@@SNIPSTART typescript-pattern-eager-workflow-start-starter
// starter.ts — starts the Worker in the same process, then executes the Workflow eagerly
import { NativeConnection, Worker } from '@temporalio/worker';
import { Client } from '@temporalio/client';
import * as activities from './activities';
import { transactionWorkflow } from './workflows';
import { TASK_QUEUE, Transaction, TransactionRequest } from './shared';

export async function runTransaction(connection: NativeConnection): Promise<Transaction> {
  // The Client and the Worker must share this NativeConnection for eager dispatch to work.
  const worker = await Worker.create({
    connection,
    taskQueue: TASK_QUEUE,
    workflowsPath: require.resolve('./workflows'),
    activities,
  });

  const client = new Client({ connection });

  return await worker.runUntil(async () => {
    const handle = await client.workflow.start(transactionWorkflow, {
      args: [{ amount: 100.0, currency: 'USD' } satisfies TransactionRequest],
      workflowId: 'eager-workflow-start-demo',
      taskQueue: TASK_QUEUE,
      requestEagerStart: true, // Dispatch first WorkflowTask inline
    });

    return await handle.result();
  });
}

async function run() {
  const connection = await NativeConnection.connect({ address: 'localhost:7233' });
  const result = await runTransaction(connection);
  console.log(`Transaction complete: ID=${result.id} Status=${result.status}`);
  await connection.close();
}

if (require.main === module) {
  run().catch((err) => {
    console.error(err);
    process.exit(1);
  });
}
// @@@SNIPEND
