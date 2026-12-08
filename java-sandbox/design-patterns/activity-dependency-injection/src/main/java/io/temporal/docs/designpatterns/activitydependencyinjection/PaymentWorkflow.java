package io.temporal.docs.designpatterns.activitydependencyinjection;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface PaymentWorkflow {
    @WorkflowMethod
    void processPayment(String orderId, int amount, String email);
}
