package io.temporal.docs.designpatterns.eventaccumulator;

import io.temporal.activity.ActivityInterface;
import java.util.List;

@ActivityInterface
public interface Activities {
  /** Processes one accumulated batch. */
  String processItems(String bucketKey, List<Shared.OrderItem> items);

  class Impl implements Activities {
    @Override
    public String processItems(String bucketKey, List<Shared.OrderItem> items) {
      return "Order " + bucketKey + ": " + items.size() + " items fulfilled";
    }
  }
}
