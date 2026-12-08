package io.temporal.docs.designpatterns.mapreducetree;

// @@@SNIPSTART java-pattern-mapreduce-tree-leaf-interface
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface LeafWorkflow {
  @WorkflowMethod
  void run(String record, String parentWorkflowId);
}
// @@@SNIPEND
