package io.temporal.docs.designpatterns.earlyreturn;

import io.temporal.activity.ActivityInterface;
import io.temporal.failure.ApplicationFailure;
import java.util.UUID;

@ActivityInterface
public interface TransactionActivities {
  Transaction mintTransactionId(TransactionRequest request);

  /** Validates the transaction. */
  Transaction initTransaction(Transaction tx);

  void completeTransaction(Transaction tx);

  void cancelTransaction(Transaction tx);

  class Impl implements TransactionActivities {
    @Override
    public Transaction mintTransactionId(TransactionRequest request) {
      return new Transaction("tx-" + UUID.randomUUID(), request.amount() > 0 ? "NEW" : "INVALID");
    }

    @Override
    public Transaction initTransaction(Transaction tx) {
      if (tx.status().equals("INVALID")) {
        throw ApplicationFailure.newNonRetryableFailure("invalid amount", "InvalidAmount");
      }
      return new Transaction(tx.id(), "INITIALIZED");
    }

    @Override
    public void completeTransaction(Transaction tx) {}

    @Override
    public void cancelTransaction(Transaction tx) {}
  }
}
