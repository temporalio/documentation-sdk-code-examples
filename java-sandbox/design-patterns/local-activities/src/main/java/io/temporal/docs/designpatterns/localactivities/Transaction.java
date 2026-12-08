package io.temporal.docs.designpatterns.localactivities;

public class Transaction {
  public String id;
  public int amount;
  public String status;

  public Transaction() {}

  public Transaction(String id, int amount, String status) {
    this.id = id;
    this.amount = amount;
    this.status = status;
  }
}
