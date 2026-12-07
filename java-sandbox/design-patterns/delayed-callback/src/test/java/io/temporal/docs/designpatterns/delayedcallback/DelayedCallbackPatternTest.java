package io.temporal.docs.designpatterns.delayedcallback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DelayedCallbackPatternTest {
  private TestWorkflowEnvironment testEnv;
  private WorkflowClient client;
  private HttpServer server;
  private final List<String> received = new CopyOnWriteArrayList<>();

  @BeforeEach
  void setUp() throws IOException {
    testEnv = TestWorkflowEnvironment.newInstance();
    Worker worker = testEnv.newWorker(Shared.TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(
        OrderWorkflow.Impl.class, DelayedCallbackWorkflow.Impl.class, JobWorkflow.Impl.class);
    worker.registerActivitiesImplementations(new Activities.Impl(), new AsyncJobActivityImpl());
    testEnv.start();
    client = testEnv.getWorkflowClient();

    // A local HTTP server that records the bodies POSTed to it.
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/callback",
        exchange -> {
          received.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          exchange.sendResponseHeaders(200, -1);
          exchange.close();
        });
    server.start();
  }

  @AfterEach
  void tearDown() {
    server.stop(0);
    testEnv.close();
  }

  private <T> T stub(Class<T> type) {
    return client.newWorkflowStub(
        type,
        WorkflowOptions.newBuilder()
            .setTaskQueue(Shared.TASK_QUEUE)
            .setWorkflowId("test-" + UUID.randomUUID())
            .build());
  }

  @Test
  void inboundWebhookStartsTheOrderAndDeliversThePayment() {
    String result = Starter.sendWebhook(client);

    assertTrue(result.startsWith("Payment pay-"), result);
    assertTrue(result.endsWith("processed for 99.99"), result);
  }

  @Test
  void orderTimesOutWithoutAPayment() {
    assertEquals(
        "Order o-1: timed out waiting for payment",
        stub(OrderWorkflow.class).run(new Shared.OrderInput("o-1", 10)));
  }

  @Test
  void outboundCallbackFiresAfterTheDelay() {
    String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/callback";
    long start = testEnv.currentTimeMillis();
    DelayedCallbackWorkflow workflow = stub(DelayedCallbackWorkflow.class);
    WorkflowClient.start(workflow::run, new Shared.CallbackInput(url, "order shipped", 3600));
    testEnv.sleep(Duration.ofMinutes(30));
    assertEquals(List.of(), received, "still sleeping");

    WorkflowStub.fromTyped(workflow).getResult(Void.class);

    assertEquals(List.of("{\"data\":\"order shipped\"}"), received);
    assertTrue(testEnv.currentTimeMillis() - start >= Duration.ofHours(1).toMillis());
  }

  @Test
  void callbackCompletesTheActivityWithItsResult() throws InterruptedException {
    ExternalService.TASK_TOKENS.clear();
    JobWorkflow workflow = stub(JobWorkflow.class);
    WorkflowClient.start(workflow::run, new Shared.JobInput("train model"));
    // Wait for submitJob to record its task token.
    for (int i = 0; i < 100 && ExternalService.TASK_TOKENS.isEmpty(); i++) {
      Thread.sleep(100);
    }
    byte[] taskToken = ExternalService.TASK_TOKENS.values().iterator().next();

    client.newActivityCompletionClient().complete(taskToken, "model trained");

    assertEquals("model trained", WorkflowStub.fromTyped(workflow).getResult(String.class));
  }
}
