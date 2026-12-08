package io.temporal.docs.designpatterns.eagerworkflowstart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

// Runs against a dev server started from the Temporal CLI, which must be on the PATH.
// The dev server accepts eager starts and records whether it did in the Event History.
class EagerWorkflowStartPatternTest {
  private static Process devServer;
  private static String target;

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

  private static WorkflowServiceStubs connect() {
    return WorkflowServiceStubs.newServiceStubs(
        WorkflowServiceStubsOptions.newBuilder().setTarget(target).build());
  }

  private static boolean startedEagerly(WorkflowClient client, String workflowId) {
    return client
        .fetchHistory(workflowId)
        .getEvents()
        .get(0)
        .getWorkflowExecutionStartedEventAttributes()
        .getEagerExecutionAccepted();
  }

  @Test
  void starterRunsTheFirstWorkflowTaskEagerly() {
    WorkflowServiceStubs service = connect();
    try {
      WorkflowClient client = WorkflowClient.newInstance(service);
      Transaction result = Starter.runTransaction(client);
      assertTrue(result.id().startsWith("tx-"));
      assertEquals("SETTLED", result.status());

      // The server handed the first Workflow Task to the starter's own Worker.
      assertTrue(startedEagerly(client, "eager-workflow-start-demo"));
    } finally {
      service.shutdownNow();
    }
  }

  @Test
  void aWorkerOnAnotherClientGetsNoEagerTask() {
    WorkflowServiceStubs workerService = connect();
    WorkflowServiceStubs starterService = connect();
    WorkerFactory factory = WorkerFactory.newInstance(WorkflowClient.newInstance(workerService));
    try {
      Worker worker = factory.newWorker(Shared.TASK_QUEUE);
      worker.registerWorkflowImplementationTypes(TransactionWorkflowImpl.class);
      worker.registerActivitiesImplementations(new ActivitiesImpl());
      factory.start();

      // The Worker and the starter use separate clients, as in separate processes.
      WorkflowClient starter = WorkflowClient.newInstance(starterService);
      String workflowId = "eager-java-" + UUID.randomUUID();
      TransactionWorkflow workflow =
          starter.newWorkflowStub(
              TransactionWorkflow.class,
              WorkflowOptions.newBuilder()
                  .setTaskQueue(Shared.TASK_QUEUE)
                  .setWorkflowId(workflowId)
                  .setDisableEagerExecution(false)
                  .build());

      // The start falls back to normal dispatch and still completes.
      assertEquals(
          "SETTLED", workflow.processTransaction(new TransactionRequest(100.00, "USD")).status());
      assertFalse(startedEagerly(starter, workflowId));
    } finally {
      factory.shutdownNow();
      workerService.shutdownNow();
      starterService.shutdownNow();
    }
  }
}
