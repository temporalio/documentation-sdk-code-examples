package io.temporal.docs.designpatterns.signalwithstart;

import io.temporal.workflow.Workflow;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// @@@SNIPSTART java-pattern-signal-with-start-workflow
public class ShoppingCartWorkflowImpl implements ShoppingCartWorkflow {
  private Set<String> processedItems = new HashSet<>();
  private List<CartItem> items = new ArrayList<>();

  @Override
  public void run() {
    Workflow.await(() -> false); // Run forever (entity workflow)
  }

  @Override
  public void addItem(String itemId, String productId, int quantity) {
    if (!processedItems.add(itemId)) {
      return; // Idempotency: ignore duplicate signals
    }
    items.add(new CartItem(productId, quantity));
  }

  @Override
  public List<CartItem> getItems() {
    return items;
  }
}
// @@@SNIPEND
