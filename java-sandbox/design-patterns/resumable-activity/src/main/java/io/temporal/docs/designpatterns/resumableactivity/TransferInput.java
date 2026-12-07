package io.temporal.docs.designpatterns.resumableactivity;

public record TransferInput(String fromAccount, String toAccount, double amount) {
  public String getFromAccount() {
    return fromAccount;
  }

  public String getToAccount() {
    return toAccount;
  }

  public double getAmount() {
    return amount;
  }
}
