package io.temporal.docs.designpatterns.saga;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface AccountActivities {
  // Forward steps
  void createAccount(OpenAccountRequest req);

  void addAddress(OpenAccountRequest req);

  void addClient(OpenAccountRequest req);

  void addBankAccount(OpenAccountRequest req);

  // Compensations
  void clearPostalAddresses(OpenAccountRequest req);

  void removeClient(OpenAccountRequest req);

  void disconnectBankAccounts(OpenAccountRequest req);
}
