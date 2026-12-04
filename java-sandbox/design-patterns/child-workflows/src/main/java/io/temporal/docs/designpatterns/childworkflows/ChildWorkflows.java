package io.temporal.docs.designpatterns.childworkflows;

import io.temporal.workflow.Workflow;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.time.Duration;

/** The Child Workflows that the parent examples start. */
public final class ChildWorkflows {
  /** ApprovalWorkflow approves orders up to this amount. */
  public static final double APPROVAL_LIMIT = 1000;

  private ChildWorkflows() {}

  @WorkflowInterface
  public interface ChildWorkflow {
    @WorkflowMethod
    String processData(String input);
  }

  public static class ChildWorkflowImpl implements ChildWorkflow {
    @Override
    public String processData(String input) {
      return "processed " + input;
    }
  }

  /** Keeps running after its parent completes. */
  @WorkflowInterface
  public interface LongRunningChildWorkflow {
    @WorkflowMethod
    String longRunningProcess(String data);
  }

  public static class LongRunningChildWorkflowImpl implements LongRunningChildWorkflow {
    @Override
    public String longRunningProcess(String data) {
      Workflow.sleep(Duration.ofHours(1));
      return "finished " + data;
    }
  }

  @WorkflowInterface
  public interface ApprovalWorkflow {
    @WorkflowMethod
    boolean requestApproval(Order order);
  }

  public static class ApprovalWorkflowImpl implements ApprovalWorkflow {
    @Override
    public boolean requestApproval(Order order) {
      return order.amount() <= APPROVAL_LIMIT;
    }
  }

  @WorkflowInterface
  public interface FulfillmentWorkflow {
    @WorkflowMethod
    String fulfill(Order order);
  }

  public static class FulfillmentWorkflowImpl implements FulfillmentWorkflow {
    @Override
    public String fulfill(Order order) {
      return "Order " + order.id() + " fulfilled";
    }
  }
}
