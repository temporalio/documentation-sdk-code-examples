package io.temporal.docs.designpatterns.eagerworkflowstart;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface TransactionWorkflow {
  @WorkflowMethod
  Transaction processTransaction(TransactionRequest req);
}
