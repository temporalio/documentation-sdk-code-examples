package io.temporal.docs.designpatterns.childworkflows;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.util.List;

@WorkflowInterface
public interface ParallelParentWorkflow {
  @WorkflowMethod
  String execute(List<String> items);
}
