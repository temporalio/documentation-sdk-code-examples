package io.temporal.docs.designpatterns.eagerworkflowstart;

import io.temporal.failure.ApplicationFailure;
import java.util.UUID;

public class ActivitiesImpl implements Activities {
  @Override
  public Transaction validateTransaction(TransactionRequest req) {
    if (req.amount() <= 0) {
      throw ApplicationFailure.newNonRetryableFailure(
          "invalid amount: " + req.amount(), "InvalidAmount");
    }
    return new Transaction("tx-" + UUID.randomUUID(), req.amount(), req.currency(), "VALIDATED");
  }

  @Override
  public Transaction settleTransaction(Transaction tx) {
    return new Transaction(tx.id(), tx.amount(), tx.currency(), "SETTLED");
  }
}
