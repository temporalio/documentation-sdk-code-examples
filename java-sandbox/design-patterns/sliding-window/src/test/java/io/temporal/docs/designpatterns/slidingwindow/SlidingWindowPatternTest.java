package io.temporal.docs.designpatterns.slidingwindow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

// Runs against a dev server started from the Temporal CLI, which must be on the PATH. The
// in-memory test server doesn't swap runs atomically on Continue-As-New, so a child's Signal
// can briefly find no open parent there and be dropped.
class SlidingWindowPatternTest {
  private static Process devServer;
  private static String target;
  private TestWorkflowEnvironment env;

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

  private WorkflowClient start(Activities activities) {
    env =
        TestWorkflowEnvironment.newInstance(
            TestEnvironmentOptions.newBuilder().setUseExternalService(true).setTarget(target).build());
    Worker worker = env.newWorker(Shared.TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(
        SlidingWindowWorkflowImpl.class, RecordProcessorWorkflowImpl.class);
    worker.registerActivitiesImplementations(activities);
    env.start();
    return env.getWorkflowClient();
  }

  @AfterEach
  void tearDown() {
    if (env != null) {
      env.close();
    }
  }

  private static SlidingWindowWorkflow newParent(WorkflowClient client, String workflowId) {
    return client.newWorkflowStub(
        SlidingWindowWorkflow.class,
        WorkflowOptions.newBuilder()
            .setTaskQueue(Shared.TASK_QUEUE)
            .setWorkflowId(workflowId)
            .build());
  }

  private static List<String> ids(String prefix, int count) {
    return IntStream.range(0, count).mapToObj(i -> prefix + i).toList();
  }

  @Test
  void keepsAtMostWindowSizeChildrenRunningAcrossContinueAsNew() {
    AtomicInteger inFlight = new AtomicInteger();
    AtomicInteger maxInFlight = new AtomicInteger();
    List<String> processed = new CopyOnWriteArrayList<>();
    WorkflowClient client =
        start(
            recordId -> {
              maxInFlight.accumulateAndGet(inFlight.incrementAndGet(), Math::max);
              try {
                Thread.sleep(200);
              } catch (InterruptedException e) {
                throw new RuntimeException(e);
              }
              processed.add(recordId);
              inFlight.decrementAndGet();
            });

    String workflowId = "sliding-window-java-" + UUID.randomUUID();
    SlidingWindowWorkflow parent = newParent(client, workflowId);
    List<String> recordIds = ids("r", 10);
    WorkflowExecution first = WorkflowClient.start(parent::run, new SlidingWindowInput(recordIds, 3));
    assertEquals(10, client.newUntypedWorkflowStub(workflowId).getResult(Integer.class));

    // The parent continued as new, so the run that returned isn't the first one.
    String lastRunId =
        client.newUntypedWorkflowStub(workflowId).describe().getExecution().getRunId();
    assertNotEquals(first.getRunId(), lastRunId);

    // Every record was processed exactly once, never more than the window at a time.
    List<String> sorted = new ArrayList<>(processed);
    sorted.sort(null);
    List<String> expected = new ArrayList<>(recordIds);
    expected.sort(null);
    assertEquals(expected, sorted);
    assertEquals(3, maxInFlight.get());
  }

  @Test
  void childCompletesWhenTheParentIsAlreadyClosed() throws InterruptedException {
    CountDownLatch started = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    WorkflowClient client =
        start(
            recordId -> {
              started.countDown();
              try {
                release.await();
              } catch (InterruptedException e) {
                throw new RuntimeException(e);
              }
            });

    String parentId = "sliding-window-java-" + UUID.randomUUID();
    WorkflowClient.start(
        newParent(client, parentId)::run, new SlidingWindowInput(List.of("a"), 1));
    started.await(10, TimeUnit.SECONDS);
    client.newUntypedWorkflowStub(parentId).terminate("test");
    release.countDown();

    // The child's signal finds no open parent, and the child ignores that.
    WorkflowStub child = client.newUntypedWorkflowStub(parentId + "/record-a");
    child.getResult(Void.class);
  }

  @Test
  void countsEveryCompletionWhenChildrenFinishQuickly() throws TimeoutException {
    WorkflowClient client = start(recordId -> {});

    // Completion Signals arrive while the parent is starting the next child. The
    // parent must count each one, including any that arrive just before Continue-As-New.
    String workflowId = "sliding-window-java-" + UUID.randomUUID();
    WorkflowClient.start(
        newParent(client, workflowId)::run, new SlidingWindowInput(ids("q", 30), 3));
    assertEquals(
        30,
        client
            .newUntypedWorkflowStub(workflowId)
            .getResult(30, TimeUnit.SECONDS, Integer.class));
  }
}
