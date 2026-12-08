package io.temporal.docs.designpatterns.earlyreturnlocal;

import io.temporal.failure.ApplicationFailure;
import java.util.UUID;

public class ActivitiesImpl implements Activities {
  // How long the settlement step takes, so callers can see the early return.
  public static final long COMPLETION_MILLIS = 2000;

  @Override
  public Transaction validateTransaction(TransactionRequest req) {
    if (req.amount <= 0) {
      throw ApplicationFailure.newNonRetryableFailure(
          "invalid amount: " + req.amount, "InvalidAmount");
    }
    return new Transaction("tx-" + UUID.randomUUID(), req.amount, req.currency, "VALIDATED");
  }

  @Override
  public Transaction initTransaction(Transaction tx) {
    if (!tx.currency.equals("USD") && !tx.currency.equals("EUR")) {
      throw ApplicationFailure.newNonRetryableFailure(
          "no ledger for currency " + tx.currency, "UnsupportedCurrency");
    }
    return new Transaction(tx.id, tx.amount, tx.currency, "INITIALIZED");
  }

  @Override
  public void completeTransaction(Transaction tx) {
    try {
      Thread.sleep(COMPLETION_MILLIS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  @Override
  public void cancelTransaction(Transaction tx) {}
}
