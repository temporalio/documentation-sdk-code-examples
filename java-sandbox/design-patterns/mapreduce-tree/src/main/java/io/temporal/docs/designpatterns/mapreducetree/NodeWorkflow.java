package io.temporal.docs.designpatterns.mapreducetree;

// @@@SNIPSTART java-pattern-mapreduce-tree-node-interface
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.util.List;

@WorkflowInterface
public interface NodeWorkflow {
  @WorkflowMethod
  List<String> run(List<String> records, int depth, String parentWorkflowId);

  @SignalMethod(name = Shared.RESULT_SIGNAL)
  void nodeResult(String id, List<String> results);
}
// @@@SNIPEND
