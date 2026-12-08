package io.temporal.docs.designpatterns.downstreamratelimiting;

import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import io.temporal.worker.WorkerOptions;

public final class WorkerSetup {
  /** Registers a dedicated rate-limited Worker with the factory and starts it. */
  public static void startRateLimitedWorker(WorkerFactory factory) {
    // @@@SNIPSTART java-pattern-downstream-rate-limiting-worker
    // This is a dedicated worker for rate-limited activities.
    // You will also need a separate worker registered on your workflow task queue.
    WorkerOptions rateLimitedOptions =
        WorkerOptions.newBuilder().setMaxTaskQueueActivitiesPerSecond(5.0).build();

    Worker rateLimitedWorker = factory.newWorker("rate-limited-tq", rateLimitedOptions);
    rateLimitedWorker.registerActivitiesImplementations(new RateLimitedActivitiesImpl());
    factory.start();
    // @@@SNIPEND
  }

  private WorkerSetup() {}
}
