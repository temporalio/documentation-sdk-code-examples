package io.temporal.docs.designpatterns.localactivities;

import io.temporal.failure.ApplicationFailure;

public class ActivitiesImpl implements Activities {
  @Override
  public Transaction validateTransaction(TransactionRequest req) {
    if (req.amount <= 0) {
      throw ApplicationFailure.newNonRetryableFailure("Amount must be positive", "InvalidAmount");
    }
    return new Transaction(req.id, req.amount, "validated");
  }

  @Override
  public Transaction reserveFunds(Transaction tx) {
    return new Transaction(tx.id, tx.amount, "reserved");
  }

  @Override
  public Transaction settleTransaction(Transaction tx) {
    return new Transaction(tx.id, tx.amount, "settled");
  }
}
