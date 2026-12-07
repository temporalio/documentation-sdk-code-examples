package io.temporal.docs.designpatterns.fixedwalltimeretries;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface PaymentActivities {
  /** Asks the payment processor to authorize the transaction. */
  String authorizeTransaction(String transactionId);
}
