package io.temporal.docs.designpatterns.earlyreturnlocal;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface Activities {
  Transaction validateTransaction(TransactionRequest req);

  /** Opens the transaction in the ledger for its currency. */
  Transaction initTransaction(Transaction tx);

  /** Settles the transaction with slow external systems. */
  void completeTransaction(Transaction tx);

  /** Releases anything Phase 1 set up for the transaction. */
  void cancelTransaction(Transaction tx);
}
