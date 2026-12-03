package io.temporal.docs.designpatterns.saga;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowOptions;
import io.temporal.failure.ApplicationFailure;
import java.io.IOException;
import java.util.UUID;

public class SagaStarter {
  public static void main(String[] args) throws IOException {
    WorkflowClient client = SagaWorker.connect();

    String accountId = "acct-" + UUID.randomUUID().toString().substring(0, 6);
    String bankAccountId = "bank-" + UUID.randomUUID().toString().substring(0, 6);
    OpenAccountWorkflow workflow =
        client.newWorkflowStub(
            OpenAccountWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(SagaWorker.TASK_QUEUE)
                .setWorkflowId("open-account-" + accountId)
                .build());

    System.out.println("Started Workflow open-account-" + accountId);
    try {
      System.out.println(
          workflow.openAccount(
              new OpenAccountRequest(accountId, "1 Main St", "client@example.com", bankAccountId)));
    } catch (WorkflowFailedException e) {
      // This sample fails on purpose, so report the failure instead of crashing.
      // The cause chain is ActivityFailure -> ApplicationFailure; report the root cause.
      Throwable cause = e;
      while (cause.getCause() != null) {
        cause = cause.getCause();
      }
      String message =
          cause instanceof ApplicationFailure failure
              ? failure.getOriginalMessage()
              : cause.getMessage();
      System.out.println("Workflow failed after compensating: " + message);
    }
    System.exit(0);
  }
}
