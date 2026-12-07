package io.temporal.docs.designpatterns.earlyreturn;

import io.temporal.api.enums.v1.WorkflowIdConflictPolicy;
import io.temporal.client.UpdateOptions;
import io.temporal.client.WithStartWorkflowOperation;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowUpdateHandle;
import io.temporal.client.WorkflowUpdateStage;
import java.util.concurrent.ExecutionException;

// @@@SNIPSTART java-pattern-early-return-client
public class TransactionClient {
  public static TxResult startTransaction(
      WorkflowClient client, TransactionRequest txRequest, String workflowId)
      throws InterruptedException, ExecutionException {
    TransactionWorkflow workflow =
        client.newWorkflowStub(
            TransactionWorkflow.class,
            WorkflowOptions.newBuilder()
                .setWorkflowId(workflowId)
                .setTaskQueue("transactions")
                .setWorkflowIdConflictPolicy(
                    WorkflowIdConflictPolicy.WORKFLOW_ID_CONFLICT_POLICY_FAIL)
                .build());

    WorkflowUpdateHandle<TxResult> updateHandle =
        WorkflowClient.startUpdateWithStart(
            workflow::returnInitResult,
            UpdateOptions.<TxResult>newBuilder()
                .setWaitForStage(WorkflowUpdateStage.COMPLETED)
                .build(),
            new WithStartWorkflowOperation<>(workflow::processTransaction, txRequest));

    // Get initialization result immediately
    TxResult result = updateHandle.getResultAsync().get();

    // Use transaction ID immediately while workflow continues
    System.out.println("Transaction initialized: " + result.id());
    return result;
  }
}
// @@@SNIPEND
