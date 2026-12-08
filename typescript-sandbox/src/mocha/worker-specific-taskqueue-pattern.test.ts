import { TestWorkflowEnvironment } from '@temporalio/testing';
import { NativeConnection, Worker } from '@temporalio/worker';
import { after, before, describe, it } from 'mocha';
import assert from 'assert';
import { randomUUID } from 'crypto';
import { mkdtemp, readFile, writeFile } from 'fs/promises';
import os from 'os';
import path from 'path';
import { setTimeout as sleep } from 'timers/promises';
import { DEFAULT_TASK_QUEUE } from '../design-patterns/worker-specific-taskqueue/shared';
import { createWorkers } from '../design-patterns/worker-specific-taskqueue/worker';
import { fileProcessingWorkflow } from '../design-patterns/worker-specific-taskqueue/workflows';

describe('Worker-Specific Task Queues design pattern', function () {
  this.timeout(60_000);
  let testEnv: TestWorkflowEnvironment;
  const connections: NativeConnection[] = [];

  before(async () => {
    testEnv = await TestWorkflowEnvironment.createLocal();
  });

  after(async () => {
    for (const connection of connections) {
      // The lost host's host-specific Worker never runs, so it still holds its connection.
      await connection.close().catch(() => {});
    }
    await testEnv?.teardown();
  });

  // Each host has its own connection, as if it ran in its own process.
  async function newHost(name: string) {
    const connection = await NativeConnection.connect({ address: testEnv.address });
    connections.push(connection);
    const hostTaskQueue = `FileProcessing-${name}-${randomUUID()}`;
    const [defaultWorker, hostWorker] = await createWorkers(connection, hostTaskQueue);
    return { hostTaskQueue, defaultWorker, hostWorker };
  }

  async function inputFile(text: string): Promise<[string, string]> {
    const dir = await mkdtemp(path.join(os.tmpdir(), 'input-'));
    const source = path.join(dir, 'input.txt');
    await writeFile(source, text);
    return [source, path.join(dir, 'output.txt')];
  }

  /** The Activity type and Task Queue of every Activity the Workflow scheduled. */
  async function scheduled(workflowId: string): Promise<[string, string][]> {
    const history = await testEnv.client.workflow.getHandle(workflowId).fetchHistory();
    return (history.events ?? [])
      .map((e) => e.activityTaskScheduledEventAttributes)
      .filter((a) => a != null)
      .map((a) => [a.activityType?.name ?? '', a.taskQueue?.name ?? '']);
  }

  function startWorkflow(source: string, destination: string) {
    return testEnv.client.workflow.start(fileProcessingWorkflow, {
      args: [source, destination],
      workflowId: `file-processing-ts-${randomUUID()}`,
      taskQueue: DEFAULT_TASK_QUEUE,
    });
  }

  async function runningAll(workers: Worker[], fn: () => Promise<void>) {
    let run = fn;
    for (const worker of workers) {
      const inner = run;
      run = () => worker.runUntil(inner);
    }
    await run();
  }

  it('processes and uploads on the host that downloaded', async () => {
    const hosts = [await newHost('host1'), await newHost('host2')];
    const hostQueues = hosts.map((h) => h.hostTaskQueue);
    const files = await Promise.all([0, 1, 2, 3].map((i) => inputFile(`file ${i}`)));
    const workflowIds: string[] = [];

    await runningAll(
      hosts.flatMap((h) => [h.defaultWorker, h.hostWorker]),
      async () => {
        const handles = await Promise.all(files.map(([source, destination]) => startWorkflow(source, destination)));
        await Promise.all(handles.map((h) => h.result()));
        workflowIds.push(...handles.map((h) => h.workflowId));
      },
    );

    for (const [i, [, destination]] of files.entries()) {
      assert.equal(await readFile(destination, 'utf8'), `FILE ${i}`);
    }
    for (const workflowId of workflowIds) {
      // Download ran on the shared queue; process and upload ran on one host's queue.
      const [download, process, upload] = await scheduled(workflowId);
      assert.deepEqual(download, ['download', DEFAULT_TASK_QUEUE]);
      assert.equal(process[0], 'process');
      assert.equal(upload[0], 'upload');
      assert.equal(process[1], upload[1]);
      assert.ok(hostQueues.includes(process[1]));
    }
  });

  it('retries the sequence on another host when the host is gone', async () => {
    const lost = await newHost('lost');
    const healthy = await newHost('healthy');
    const [source, destination] = await inputFile('survives a lost host');

    // Only the lost host polls the shared queue, so it downloads the file.
    const handle = await lost.defaultWorker.runUntil(async () => {
      const handle = await startWorkflow(source, destination);
      while (
        !(await scheduled(handle.workflowId)).some(
          ([name, queue]) => name === 'process' && queue === lost.hostTaskQueue,
        )
      ) {
        await sleep(100);
      }
      return handle;
    });
    // The lost host's host-specific Worker never runs, so process times out after
    // the 10-second Schedule-to-Start timeout and the Workflow starts over.
    await runningAll([healthy.defaultWorker, healthy.hostWorker], () => handle.result());

    assert.equal(await readFile(destination, 'utf8'), 'SURVIVES A LOST HOST');
    assert.deepEqual(await scheduled(handle.workflowId), [
      ['download', DEFAULT_TASK_QUEUE],
      ['process', lost.hostTaskQueue],
      ['download', DEFAULT_TASK_QUEUE],
      ['process', healthy.hostTaskQueue],
      ['upload', healthy.hostTaskQueue],
    ]);
  });
});
