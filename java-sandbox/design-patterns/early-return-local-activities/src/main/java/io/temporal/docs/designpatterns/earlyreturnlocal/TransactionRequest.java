package io.temporal.docs.designpatterns.earlyreturnlocal;

public class TransactionRequest {
  public double amount;
  public String currency;

  public TransactionRequest() {}

  public TransactionRequest(double amount, String currency) {
    this.amount = amount;
    this.currency = currency;
  }
}
