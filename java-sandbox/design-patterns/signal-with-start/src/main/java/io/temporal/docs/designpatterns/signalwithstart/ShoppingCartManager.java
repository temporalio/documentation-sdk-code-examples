package io.temporal.docs.designpatterns.signalwithstart;

import io.temporal.client.BatchRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;

// @@@SNIPSTART java-pattern-signal-with-start-client
public class ShoppingCartManager {
  private final WorkflowClient workflowClient;

  public ShoppingCartManager(WorkflowClient workflowClient) {
    this.workflowClient = workflowClient;
  }

  public void addItem(String cartId, String itemId, String productId, int quantity) {
    WorkflowOptions options = WorkflowOptions.newBuilder()
        .setWorkflowId("cart-" + cartId)
        .setTaskQueue("carts")
        .build();

    ShoppingCartWorkflow workflow =
        workflowClient.newWorkflowStub(ShoppingCartWorkflow.class, options);

    // Atomically start workflow (if needed) and deliver signal
    BatchRequest request = workflowClient.newSignalWithStartRequest();
    request.add(workflow::run);
    request.add(workflow::addItem, itemId, productId, quantity);
    workflowClient.signalWithStart(request);
  }
}
// @@@SNIPEND
