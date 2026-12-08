package io.temporal.docs.designpatterns.earlyreturnlocal;

import io.temporal.workflow.UpdateMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface TransactionWorkflow {
  @WorkflowMethod
  void processTransaction(TransactionRequest req);

  @UpdateMethod
  Transaction getResult(TransactionRequest req);
}
