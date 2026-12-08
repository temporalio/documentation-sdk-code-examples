package io.temporal.docs.designpatterns.localactivities;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface Activities {
  Transaction validateTransaction(TransactionRequest req);

  Transaction reserveFunds(Transaction tx);

  Transaction settleTransaction(Transaction tx);
}
