package io.temporal.docs.designpatterns.saga;

import io.temporal.failure.ApplicationFailure;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AccountActivitiesImpl implements AccountActivities {
  private static final Logger log = LoggerFactory.getLogger(AccountActivitiesImpl.class);

  // Forward steps. Each one would call a separate service in a real application.

  @Override
  public void createAccount(OpenAccountRequest req) {
    log.info("Created account {}", req.accountId());
  }

  @Override
  public void addAddress(OpenAccountRequest req) {
    log.info("Added address \"{}\" to account {}", req.address(), req.accountId());
  }

  @Override
  public void addClient(OpenAccountRequest req) {
    log.info("Added client {} to account {}", req.clientEmail(), req.accountId());
  }

  @Override
  public void addBankAccount(OpenAccountRequest req) {
    // Fail on purpose so the Workflow runs its compensations.
    // Non-retryable, so the failure reaches the Workflow without retry delays.
    throw ApplicationFailure.newNonRetryableFailure(
        "Bank rejected account " + req.bankAccountId(), "BankAccountRejected");
  }

  // Compensations. Each one is idempotent and safe to run when its forward step
  // never ran, because the Workflow registers it before running that step.

  @Override
  public void clearPostalAddresses(OpenAccountRequest req) {
    log.info("Compensation: cleared postal addresses for account {}", req.accountId());
  }

  @Override
  public void removeClient(OpenAccountRequest req) {
    log.info(
        "Compensation: removed client {} from account {}", req.clientEmail(), req.accountId());
  }

  @Override
  public void disconnectBankAccounts(OpenAccountRequest req) {
    log.info("Compensation: disconnected bank accounts from account {}", req.accountId());
  }
}
