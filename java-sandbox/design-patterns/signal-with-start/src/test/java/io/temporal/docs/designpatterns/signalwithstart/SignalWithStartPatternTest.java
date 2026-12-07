package io.temporal.docs.designpatterns.signalwithstart;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.temporal.client.WorkflowClient;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SignalWithStartPatternTest {
  private TestWorkflowEnvironment testEnv;
  private WorkflowClient client;
  private ShoppingCartManager manager;

  @BeforeEach
  void setUp() {
    testEnv = TestWorkflowEnvironment.newInstance();
    Worker worker = testEnv.newWorker("carts");
    worker.registerWorkflowImplementationTypes(ShoppingCartWorkflowImpl.class);
    testEnv.start();
    client = testEnv.getWorkflowClient();
    manager = new ShoppingCartManager(client);
  }

  @AfterEach
  void tearDown() {
    testEnv.close();
  }

  private String runId(String workflowId) {
    return client.newUntypedWorkflowStub(workflowId).describe().getExecution().getRunId();
  }

  private List<CartItem> items(String workflowId) {
    return client.newWorkflowStub(ShoppingCartWorkflow.class, workflowId).getItems();
  }

  @Test
  void firstItemStartsTheCartAndLaterItemsReuseIt() {
    manager.addItem("java-1", "item-1", "apple", 2);
    String firstRun = runId("cart-java-1");

    manager.addItem("java-1", "item-2", "pear", 1);

    assertEquals(firstRun, runId("cart-java-1"));
    assertEquals(
        List.of(new CartItem("apple", 2), new CartItem("pear", 1)), items("cart-java-1"));
  }

  @Test
  void duplicateItemIdIsIgnored() {
    manager.addItem("java-2", "item-1", "apple", 2);
    manager.addItem("java-2", "item-1", "apple", 2);

    assertEquals(List.of(new CartItem("apple", 2)), items("cart-java-2"));
  }
}
