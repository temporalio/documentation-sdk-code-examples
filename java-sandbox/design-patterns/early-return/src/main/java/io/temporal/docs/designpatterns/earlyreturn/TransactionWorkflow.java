package io.temporal.docs.designpatterns.earlyreturn;

import io.temporal.workflow.UpdateMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface TransactionWorkflow {
  @WorkflowMethod
  TxResult processTransaction(TransactionRequest txRequest);

  @UpdateMethod
  TxResult returnInitResult();
}
