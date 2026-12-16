package io.temporal.docs.designpatterns.downstreamratelimiting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.temporal.api.enums.v1.TaskQueueType;
import io.temporal.api.taskqueue.v1.PollerInfo;
import io.temporal.api.taskqueue.v1.TaskQueue;
import io.temporal.api.workflowservice.v1.DescribeTaskQueueRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

// Runs against a dev server started from the Temporal CLI, which must be on the PATH.
// The server enforces the Task Queue rate limit.
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DownstreamRateLimitingPatternTest {
  private static final int REQUESTS = 20;
  // With a one-second initial burst, 20 requests span about 3 seconds at 5/s
  // or 1 second at 10/s. The 2-second bound separates those rates while leaving
  // headroom for dispatch and Activity delivery timing.
  private static final Duration MIN_SPAN = Duration.ofSeconds(2);

  private static Process devServer;
  private static String target;
  private static WorkflowServiceStubs service;
  private static WorkflowClient client;
  private final List<WorkerFactory> factories = new ArrayList<>();
  private final List<WorkflowServiceStubs> workerConnections = new ArrayList<>();

  @BeforeAll
  static void startDevServer() throws IOException, InterruptedException {
    int port;
    try (ServerSocket socket = new ServerSocket(0)) {
      port = socket.getLocalPort();
    }
    target = "127.0.0.1:" + port;
    // One partition per Task Queue. DescribeTaskQueue lists only the root partition's
    // pollers, and with several partitions a Worker polling another partition can stay
    // unlisted for close to a minute, so startRateLimitedWorkers would time out.
    devServer =
        new ProcessBuilder(
                "temporal", "server", "start-dev", "--ip", "127.0.0.1", "--port",
                String.valueOf(port), "--headless", "--log-level", "error",
                "--dynamic-config-value", "matching.numTaskqueueReadPartitions=1",
                "--dynamic-config-value", "matching.numTaskqueueWritePartitions=1")
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start();
    long deadline = System.currentTimeMillis() + 30_000;
    while (true) {
      try (Socket socket = new Socket("127.0.0.1", port)) {
        break;
      } catch (IOException e) {
        if (System.currentTimeMillis() > deadline) {
          throw e;
        }
        Thread.sleep(200);
      }
    }
    service = connect();
    client = WorkflowClient.newInstance(service);
  }

  @AfterAll
  static void stopDevServer() {
    if (service != null) {
      service.shutdownNow();
    }
    if (devServer != null) {
      devServer.destroy();
    }
  }

  @AfterEach
  void stopWorkers() {
    for (WorkerFactory factory : factories) {
      factory.shutdownNow();
      factory.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS);
    }
    for (WorkflowServiceStubs connection : workerConnections) {
      connection.shutdownNow();
    }
  }

  private static WorkflowServiceStubs connect() {
    return WorkflowServiceStubs.newServiceStubs(
        WorkflowServiceStubsOptions.newBuilder().setTarget(target).build());
  }

  private WorkerFactory newFactory(WorkflowClient factoryClient) {
    WorkerFactory factory = WorkerFactory.newInstance(factoryClient);
    factories.add(factory);
    return factory;
  }

  /** Runs the requests at once and returns the time from the first downstream request to the last. */
  private Duration runRequests() {
    DownstreamApi.INSTANCE.reset();
    WorkerFactory factory = newFactory(client);
    factory.newWorker(Shared.WORKFLOW_TASK_QUEUE).registerWorkflowImplementationTypes(MyWorkflowImpl.class);
    factory.start();

    List<WorkflowStub> stubs = new ArrayList<>();
    for (int i = 0; i < REQUESTS; i++) {
      MyWorkflow workflow =
          client.newWorkflowStub(
              MyWorkflow.class,
              WorkflowOptions.newBuilder()
                  .setTaskQueue(Shared.WORKFLOW_TASK_QUEUE)
                  .setWorkflowId("rate-limited-java-" + UUID.randomUUID())
                  .build());
      WorkflowClient.start(workflow::run, "request-" + i);
      stubs.add(WorkflowStub.fromTyped(workflow));
    }
    List<String> results = new ArrayList<>();
    for (WorkflowStub stub : stubs) {
      results.add(stub.getResult(String.class));
    }
    List<String> expected =
        new ArrayList<>(IntStream.range(0, REQUESTS).mapToObj(i -> "response to request-" + i).toList());
    results.sort(null);
    expected.sort(null);
    assertEquals(expected, results);

    List<Long> times = DownstreamApi.INSTANCE.requestTimes();
    assertEquals(REQUESTS, times.size());
    return Duration.ofNanos(times.get(times.size() - 1) - times.get(0));
  }

  /** Starts count rate-limited Workers, each with its own connection as if it ran in its own process. */
  private void startRateLimitedWorkers(int count) throws InterruptedException {
    Set<String> identities = new java.util.HashSet<>();
    for (int i = 0; i < count; i++) {
      String identity = "rate-limited-worker-" + i;
      identities.add(identity);
      WorkflowServiceStubs connection = connect();
      workerConnections.add(connection);
      WorkflowClient workerClient =
          WorkflowClient.newInstance(
              connection, WorkflowClientOptions.newBuilder().setIdentity(identity).build());
      WorkerSetup.startRateLimitedWorker(newFactory(workerClient));
    }

    // Every Worker polls the rate-limited queue.
    long deadline = System.currentTimeMillis() + 5_000;
    while (true) {
      Set<String> polling =
          service
              .blockingStub()
              .describeTaskQueue(
                  DescribeTaskQueueRequest.newBuilder()
                      .setNamespace("default")
                      .setTaskQueue(TaskQueue.newBuilder().setName(Shared.RATE_LIMITED_TASK_QUEUE))
                      .setTaskQueueType(TaskQueueType.TASK_QUEUE_TYPE_ACTIVITY)
                      .build())
              .getPollersList()
              .stream()
              .map(PollerInfo::getIdentity)
              .collect(Collectors.toSet());
      if (polling.containsAll(identities)) {
        return;
      }
      assertTrue(System.currentTimeMillis() < deadline, "Workers not polling: " + polling);
      Thread.sleep(100);
    }
  }

  @Test
  @Order(1)
  void withoutACapTheRequestsArriveAtOnce() {
    // Same Activity on a Worker with no throughput cap, for comparison.
    WorkerFactory factory = newFactory(client);
    Worker worker = factory.newWorker(Shared.RATE_LIMITED_TASK_QUEUE);
    worker.registerActivitiesImplementations(new RateLimitedActivitiesImpl());
    factory.start();
    Duration span = runRequests();
    assertTrue(span.compareTo(Duration.ofSeconds(1)) < 0, span.toString());
  }

  @Test
  @Order(2)
  void theWorkerCapsTheDownstreamRequestRate() throws InterruptedException {
    startRateLimitedWorkers(1);
    Duration span = runRequests();
    assertTrue(span.compareTo(MIN_SPAN) >= 0, span.toString());
  }

  @Test
  @Order(3)
  void twoWorkersShareOneLimitForTheTaskQueue() throws InterruptedException {
    // Each Worker sets 5 per second. The limit applies to the Task Queue, so together
    // they still dispatch 5 per second, not 10.
    startRateLimitedWorkers(2);
    Duration span = runRequests();
    assertTrue(span.compareTo(MIN_SPAN) >= 0, span.toString());
  }
}
