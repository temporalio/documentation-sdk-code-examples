package io.temporal.docs.designpatterns.childworkflows;

import io.temporal.docs.designpatterns.childworkflows.ChildWorkflows.ApprovalWorkflow;
import io.temporal.docs.designpatterns.childworkflows.ChildWorkflows.FulfillmentWorkflow;
import io.temporal.workflow.Workflow;

// @@@SNIPSTART java-pattern-child-workflows-conditional
public class ConditionalParentWorkflowImpl implements ConditionalParentWorkflow {
  @Override
  public String execute(Order order) {
    if (order.requiresApproval()) {
      ApprovalWorkflow approval = Workflow.newChildWorkflowStub(ApprovalWorkflow.class);
      boolean approved = approval.requestApproval(order);

      if (!approved) {
        return "Order rejected";
      }
    }

    FulfillmentWorkflow fulfillment = Workflow.newChildWorkflowStub(FulfillmentWorkflow.class);
    return fulfillment.fulfill(order);
  }
}
// @@@SNIPEND
