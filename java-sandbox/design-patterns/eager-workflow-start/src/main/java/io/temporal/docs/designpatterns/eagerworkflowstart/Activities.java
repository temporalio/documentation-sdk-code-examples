package io.temporal.docs.designpatterns.eagerworkflowstart;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface Activities {
  Transaction validateTransaction(TransactionRequest req);

  Transaction settleTransaction(Transaction tx);
}
