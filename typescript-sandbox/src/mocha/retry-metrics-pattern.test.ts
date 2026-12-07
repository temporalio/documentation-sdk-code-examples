import { Context } from '@temporalio/activity';
import { MockActivityEnvironment, TestWorkflowEnvironment } from '@temporalio/testing';
import {
  MetricCounter,
  MetricGauge,
  MetricHistogram,
  MetricMeter,
  MetricTags,
  noopMetricMeter,
} from '@temporalio/common';
import { Worker } from '@temporalio/worker';
import { after, before, beforeEach, describe, it } from 'mocha';
import assert from 'assert';
import * as activities from '../design-patterns/retry-metrics/activities';
import { setDownstreamFailures } from '../design-patterns/retry-metrics/downstream';
import { callDownstreamServiceWithTags } from '../design-patterns/retry-metrics/tagged-activities';
import { monitoredRetryWorkflow } from '../design-patterns/retry-metrics/workflows';

// A MetricMeter that records counter increments, so tests can read what the Activities emit.
class CapturingMeter implements MetricMeter {
  constructor(
    readonly increments: { name: string; tags: MetricTags }[] = [],
    private readonly tags: MetricTags = {},
  ) {}

  createCounter(name: string): MetricCounter {
    const counter = (tags: MetricTags): MetricCounter => ({
      name,
      kind: 'counter',
      valueType: 'int',
      add: (value, extraTags = {}) => {
        for (let i = 0; i < value; i++) this.increments.push({ name, tags: { ...tags, ...extraTags } });
      },
      withTags: (more) => counter({ ...tags, ...more }),
    });
    return counter(this.tags);
  }

  createHistogram(name: string): MetricHistogram {
    return noopMetricMeter.createHistogram(name);
  }

  createGauge(name: string): MetricGauge {
    return noopMetricMeter.createGauge(name);
  }

  withTags(tags: MetricTags): MetricMeter {
    return new CapturingMeter(this.increments, { ...this.tags, ...tags });
  }
}

describe('Retry Alerting via Metrics design pattern', function () {
  this.timeout(60_000);
  let meter: CapturingMeter;

  beforeEach(() => {
    meter = new CapturingMeter();
  });

  describe('with a Workflow', () => {
    let testEnv: TestWorkflowEnvironment;

    before(async () => {
      testEnv = await TestWorkflowEnvironment.createTimeSkipping();
    });

    after(async () => {
      await testEnv?.teardown();
    });

    it('increments the counter on each attempt past the threshold', async () => {
      setDownstreamFailures(7); // Attempts 1-7 fail, attempt 8 succeeds
      const worker = await Worker.create({
        connection: testEnv.nativeConnection,
        taskQueue: 'retry-metrics',
        workflowsPath: require.resolve('../design-patterns/retry-metrics/workflows'),
        // Run the real Activity, with the capturing meter in place of the Worker's.
        activities: {
          callDownstreamService: (endpoint: string) =>
            new MockActivityEnvironment({ attempt: Context.current().info.attempt }, { metricMeter: meter }).run(
              activities.callDownstreamService,
              endpoint,
            ),
        },
      });
      const result = await worker.runUntil(
        testEnv.client.workflow.execute(monitoredRetryWorkflow, {
          taskQueue: 'retry-metrics',
          workflowId: 'metrics-ts-1',
          args: ['/payments'],
        }),
      );

      assert.equal(result, 'response from /payments');
      // Attempts 6, 7, and 8 are past the threshold of 5.
      assert.equal(meter.increments.filter((i) => i.name === 'high_activity_error_count').length, 3);
    });
  });

  it('does not increment the counter at or below the threshold', async () => {
    setDownstreamFailures(0);
    await new MockActivityEnvironment({ attempt: 5 }, { metricMeter: meter }).run(
      activities.callDownstreamService,
      '/payments',
    );
    assert.deepEqual(meter.increments, []);
  });

  it('tags the metric with the Activity type and endpoint', async () => {
    setDownstreamFailures(0);
    await new MockActivityEnvironment(
      { attempt: 6, activityType: 'callDownstreamServiceWithTags' },
      { metricMeter: meter },
    ).run(callDownstreamServiceWithTags, '/payments');

    assert.equal(meter.increments.length, 1);
    // The SDK adds its own default tags too, such as namespace and taskQueue.
    assert.equal(meter.increments[0].tags.activity_type, 'callDownstreamServiceWithTags');
    assert.equal(meter.increments[0].tags.endpoint, '/payments');
    assert.equal(meter.increments[0].tags.namespace, 'test');
  });
});
