package io.temporal.docs.designpatterns.saga;

import io.temporal.activity.ActivityOptions;
import io.temporal.failure.TemporalFailure;
import io.temporal.workflow.Saga;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import org.slf4j.Logger;

// @@@SNIPSTART java-pattern-saga-pattern-workflow
public class OpenAccountWorkflowImpl implements OpenAccountWorkflow {
  private static final Logger logger = Workflow.getLogger(OpenAccountWorkflowImpl.class);

  private final AccountActivities activities =
      Workflow.newActivityStub(
          AccountActivities.class,
          ActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofSeconds(10)).build());

  @Override
  public String openAccount(OpenAccountRequest req) {
    // Run compensations one at a time, and keep going if one of them fails.
    Saga saga =
        new Saga(
            new Saga.Options.Builder()
                .setParallelCompensation(false)
                .setContinueWithError(true)
                .build());

    try {
      // Step 1: createAccount has no compensation. Leaving an empty account
      // stub on later failure is acceptable.
      activities.createAccount(req);

      // Register compensation for Step 2 BEFORE execution
      saga.addCompensation(activities::clearPostalAddresses, req);
      activities.addAddress(req);

      // Register compensation for Step 3 BEFORE execution
      saga.addCompensation(activities::removeClient, req);
      activities.addClient(req);

      // Register compensation for Step 4 BEFORE execution
      saga.addCompensation(activities::disconnectBankAccounts, req);
      activities.addBankAccount(req);

      return "Account " + req.accountId() + " opened";
    } catch (TemporalFailure e) {
      // On failure or cancellation, run the compensations in reverse order.
      // A detached scope keeps them running after the Workflow is canceled.
      Workflow.newDetachedCancellationScope(
              () -> {
                try {
                  saga.compensate();
                } catch (Saga.CompensationException compensationFailure) {
                  // Log the failure. The original error is still re-thrown.
                  logger.error("Compensation failed", compensationFailure);
                }
              })
          .run();
      // Re-throw so the Workflow Execution reports the original failure
      throw e;
    }
  }
}
// @@@SNIPEND
