import { MockActivityEnvironment } from '@temporalio/testing';
import { CancelledFailure } from '@temporalio/common';
import { after, afterEach, describe, it } from 'mocha';
import assert from 'assert';
import { mkdtempSync, rmSync, writeFileSync } from 'fs';
import { tmpdir } from 'os';
import { join } from 'path';
import * as batch from '../design-patterns/long-running-activity/batch';
import * as cancellation from '../design-patterns/long-running-activity/cancellation';
import * as progressTracking from '../design-patterns/long-running-activity/progress-tracking';
import { setHandlers } from '../design-patterns/long-running-activity/work';

const dir = mkdtempSync(join(tmpdir(), 'long-running-activity-'));

// Writes a file with n numbered lines and returns its path.
function writeFile(n: number): string {
  const path = join(dir, `data-${n}.txt`);
  writeFileSync(path, Array.from({ length: n }, (_, i) => `line-${i}`).join('\n') + '\n');
  return path;
}

describe('Long-Running Activity design pattern', function () {
  this.timeout(30_000);

  afterEach(() => setHandlers({}));
  after(() => rmSync(dir, { recursive: true, force: true }));

  // Runs a file-processing Activity and returns the lines it processed and the heartbeats it sent.
  async function runFile(
    activity: (path: string) => Promise<void>,
    path: string,
    heartbeatDetails?: unknown,
  ): Promise<[string[], unknown[]]> {
    const processed: string[] = [];
    const heartbeats: unknown[] = [];
    setHandlers({ processLine: (line) => processed.push(line) });
    const env = new MockActivityEnvironment({ heartbeatDetails });
    env.on('heartbeat', (details: unknown) => heartbeats.push(details));
    await env.run(activity, path);
    return [processed, heartbeats];
  }

  describe('progress tracking', () => {
    it('heartbeats every 100 lines', async () => {
      const [processed, heartbeats] = await runFile(progressTracking.processLargeFile, writeFile(250));
      assert.equal(processed.length, 250);
      assert.deepEqual(heartbeats, [100, 200]);
    });

    it('resumes from the last heartbeat', async () => {
      const [processed] = await runFile(progressTracking.processLargeFile, writeFile(250), 200);
      assert.equal(processed.length, 50);
      assert.equal(processed[0], 'line-200');
    });
  });

  describe('cancellation', () => {
    it('resumes from the last heartbeat', async () => {
      const [processed, heartbeats] = await runFile(cancellation.processLargeFile, writeFile(10), 5);
      assert.deepEqual(processed, ['line-5', 'line-6', 'line-7', 'line-8', 'line-9']);
      assert.deepEqual(heartbeats, [5, 6, 7, 8, 9]);
    });

    it('runs cleanup and rethrows when the Activity is cancelled', async () => {
      const env = new MockActivityEnvironment();
      let processed = 0;
      let cleanedUp = false;
      setHandlers({
        processLine: () => {
          if (++processed === 5) env.cancel();
        },
        cleanupResources: () => {
          cleanedUp = true;
        },
      });

      await assert.rejects(env.run(cancellation.processLargeFile, writeFile(1000)), CancelledFailure);
      assert.ok(cleanedUp);
      assert.ok(processed < 1000, `processed ${processed} lines after cancellation`);
    });
  });

  describe('complex progress state', () => {
    function runBatch(heartbeatDetails?: unknown): Promise<batch.BatchResult> {
      setHandlers({
        processItem: async (itemId) => {
          if (itemId === 'b') throw new Error('item b failed');
        },
      });
      return new MockActivityEnvironment({ heartbeatDetails }).run(batch.processBatch, ['a', 'b', 'c', 'd']);
    }

    it('counts processed and failed items', async () => {
      assert.deepEqual(await runBatch(), { processedCount: 3, failedCount: 1 });
    });

    it('resumes after the last processed ID', async () => {
      // The previous attempt got through "b", with one success and one failure.
      const result = await runBatch({ processedCount: 1, failedCount: 1, lastProcessedId: 'b' });
      assert.deepEqual(result, { processedCount: 3, failedCount: 1 });
    });
  });
});
