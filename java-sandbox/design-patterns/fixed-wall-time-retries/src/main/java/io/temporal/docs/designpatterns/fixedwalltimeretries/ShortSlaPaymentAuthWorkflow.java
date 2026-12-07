package io.temporal.docs.designpatterns.fixedwalltimeretries;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface ShortSlaPaymentAuthWorkflow {
  @WorkflowMethod
  String run(String transactionId);
}
