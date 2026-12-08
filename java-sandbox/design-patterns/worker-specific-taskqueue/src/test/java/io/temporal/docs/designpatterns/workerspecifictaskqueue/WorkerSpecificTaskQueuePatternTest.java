package io.temporal.docs.designpatterns.workerspecifictaskqueue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.temporal.api.history.v1.ActivityTaskScheduledEventAttributes;
import io.temporal.api.history.v1.HistoryEvent;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.WorkerFactory;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// Runs against a dev server started from the Temporal CLI, which must be on the PATH, so
// the Schedule-to-Start timeout fires in real time.
class WorkerSpecificTaskQueuePatternTest {
  private static Process devServer;
  private static String target;
  private WorkflowServiceStubs service;
  private WorkflowClient client;
  private final List<WorkerFactory> factories = new ArrayList<>();

  @BeforeAll
  static void startDevServer() throws IOException, InterruptedException {
    int port;
    try (ServerSocket socket = new ServerSocket(0)) {
      port = socket.getLocalPort();
    }
    target = "127.0.0.1:" + port;
    devServer =
        new ProcessBuilder(
                "temporal", "server", "start-dev", "--ip", "127.0.0.1", "--port",
                String.valueOf(port), "--headless", "--log-level", "error")
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start();
    long deadline = System.currentTimeMillis() + 30_000;
    while (true) {
      try (Socket socket = new Socket("127.0.0.1", port)) {
        return;
      } catch (IOException e) {
        if (System.currentTimeMillis() > deadline) {
          throw e;
        }
        Thread.sleep(200);
      }
    }
  }

  @AfterAll
  static void stopDevServer() {
    if (devServer != null) {
      devServer.destroy();
    }
  }

  @BeforeEach
  void setUp() {
    service =
        WorkflowServiceStubs.newServiceStubs(
            WorkflowServiceStubsOptions.newBuilder().setTarget(target).build());
    client = WorkflowClient.newInstance(service);
  }

  @AfterEach
  void tearDown() {
    for (WorkerFactory factory : factories) {
      factory.shutdownNow();
      factory.awaitTermination(10, TimeUnit.SECONDS);
    }
    service.shutdownNow();
  }

  /** Each host has its own Worker factory, as if it ran in its own process. */
  private WorkerFactory newHost(String hostTaskQueue) {
    WorkerFactory factory = WorkerFactory.newInstance(client);
    factories.add(factory);
    FileProcessingWorker.createWorkers(factory, hostTaskQueue);
    return factory;
  }

  private static Path[] inputFile(String text) throws IOException {
    Path dir = Files.createTempDirectory("input-");
    Path source = dir.resolve("input.txt");
    Files.writeString(source, text);
    return new Path[] {source, dir.resolve("output.txt")};
  }

  private WorkflowStub startWorkflow(Path source, Path destination) {
    FileProcessingWorkflow workflow =
        client.newWorkflowStub(
            FileProcessingWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(Shared.DEFAULT_TASK_QUEUE)
                .setWorkflowId("file-processing-java-" + UUID.randomUUID())
                .build());
    WorkflowClient.start(workflow::processFile, source.toString(), destination.toString());
    return WorkflowStub.fromTyped(workflow);
  }

  /** The Activity type and Task Queue of every Activity the Workflow scheduled. */
  private List<List<String>> scheduled(WorkflowStub stub) {
    List<List<String>> out = new ArrayList<>();
    for (HistoryEvent event :
        client.fetchHistory(stub.getExecution().getWorkflowId()).getEvents()) {
      if (event.hasActivityTaskScheduledEventAttributes()) {
        ActivityTaskScheduledEventAttributes attrs = event.getActivityTaskScheduledEventAttributes();
        out.add(List.of(attrs.getActivityType().getName(), attrs.getTaskQueue().getName()));
      }
    }
    return out;
  }

  @Test
  void processesAndUploadsOnTheHostThatDownloaded() throws IOException {
    List<String> hostQueues = new ArrayList<>();
    for (String name : List.of("host1", "host2")) {
      String hostTaskQueue = "FileProcessing-" + name + "-" + UUID.randomUUID();
      hostQueues.add(hostTaskQueue);
      newHost(hostTaskQueue).start();
    }

    List<Path[]> files = new ArrayList<>();
    List<WorkflowStub> stubs = new ArrayList<>();
    for (int i = 0; i < 4; i++) {
      Path[] file = inputFile("file " + i);
      files.add(file);
      stubs.add(startWorkflow(file[0], file[1]));
    }
    for (int i = 0; i < 4; i++) {
      stubs.get(i).getResult(Void.class);
      assertEquals("FILE " + i, Files.readString(files.get(i)[1]));

      // Download ran on the shared queue; process and upload ran on one host's queue.
      List<List<String>> scheduled = scheduled(stubs.get(i));
      assertEquals(3, scheduled.size());
      assertEquals(List.of("Download", Shared.DEFAULT_TASK_QUEUE), scheduled.get(0));
      assertEquals("Process", scheduled.get(1).get(0));
      assertEquals("Upload", scheduled.get(2).get(0));
      assertEquals(scheduled.get(1).get(1), scheduled.get(2).get(1));
      assertTrue(hostQueues.contains(scheduled.get(1).get(1)));
    }
  }

  @Test
  void retriesTheSequenceOnAnotherHostWhenTheHostIsGone()
      throws IOException, InterruptedException {
    String lostQueue = "FileProcessing-lost-" + UUID.randomUUID();
    String healthyQueue = "FileProcessing-healthy-" + UUID.randomUUID();
    Path[] file = inputFile("survives a lost host");

    // Only the lost host polls the shared queue, so it downloads the file. Its
    // host-specific Worker is never started.
    WorkerFactory lost = WorkerFactory.newInstance(client);
    factories.add(lost);
    lost.newWorker(Shared.DEFAULT_TASK_QUEUE)
        .registerWorkflowImplementationTypes(FileProcessingWorkflowImpl.class);
    lost.getWorker(Shared.DEFAULT_TASK_QUEUE)
        .registerActivitiesImplementations(new StoreActivitiesImpl(lostQueue));
    lost.start();
    WorkflowStub stub = startWorkflow(file[0], file[1]);
    List<String> processOnLost = List.of("Process", lostQueue);
    long deadline = System.currentTimeMillis() + 10_000;
    while (!scheduled(stub).contains(processOnLost)) {
      assertTrue(System.currentTimeMillis() < deadline, "process was never scheduled on the lost host");
      Thread.sleep(100);
    }
    lost.shutdownNow();
    lost.awaitTermination(10, TimeUnit.SECONDS);

    // Process times out after the 10-second Schedule-to-Start timeout and the
    // Workflow starts over on the healthy host.
    newHost(healthyQueue).start();
    stub.getResult(Void.class);

    assertEquals("SURVIVES A LOST HOST", Files.readString(file[1]));
    assertEquals(
        List.of(
            List.of("Download", Shared.DEFAULT_TASK_QUEUE),
            processOnLost,
            List.of("Download", Shared.DEFAULT_TASK_QUEUE),
            List.of("Process", healthyQueue),
            List.of("Upload", healthyQueue)),
        scheduled(stub));
  }
}
