package io.temporal.docs.designpatterns.localactivities;

public class TransactionRequest {
  public String id;
  public int amount;

  public TransactionRequest() {}

  public TransactionRequest(String id, int amount) {
    this.id = id;
    this.amount = amount;
  }
}
