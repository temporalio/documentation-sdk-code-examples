package io.temporal.docs.designpatterns.delayedstart;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/** The Workflow the first example starts with a delay. */
@WorkflowInterface
public interface DelayedStartWorkflow {
  @WorkflowMethod
  String start();

  class Impl implements DelayedStartWorkflow {
    @Override
    public String start() {
      return "started";
    }
  }
}
