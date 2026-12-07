package io.temporal.docs.designpatterns.fixedcountretries;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface WelcomeWorkflow {
  @WorkflowMethod
  String run(String userId);
}
