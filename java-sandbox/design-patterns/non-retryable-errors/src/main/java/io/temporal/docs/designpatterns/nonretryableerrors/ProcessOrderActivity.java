package io.temporal.docs.designpatterns.nonretryableerrors;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface ProcessOrderActivity {
  String processOrder(String orderId);
}
