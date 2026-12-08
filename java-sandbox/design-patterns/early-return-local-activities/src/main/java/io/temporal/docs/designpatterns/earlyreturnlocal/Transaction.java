package io.temporal.docs.designpatterns.earlyreturnlocal;

public class Transaction {
  public String id;
  public double amount;
  public String currency;
  public String status;

  public Transaction() {}

  public Transaction(String id, double amount, String currency, String status) {
    this.id = id;
    this.amount = amount;
    this.currency = currency;
    this.status = status;
  }
}
