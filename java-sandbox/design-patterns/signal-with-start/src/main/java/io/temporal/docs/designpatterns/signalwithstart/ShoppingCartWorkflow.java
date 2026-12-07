package io.temporal.docs.designpatterns.signalwithstart;

import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.util.List;

// @@@SNIPSTART java-pattern-signal-with-start-workflow-interface
@WorkflowInterface
public interface ShoppingCartWorkflow {
  @WorkflowMethod
  void run();

  @SignalMethod
  void addItem(String itemId, String productId, int quantity);

  // Queries return the cart's contents, because Signals don't return values
  @QueryMethod
  List<CartItem> getItems();
}
// @@@SNIPEND
