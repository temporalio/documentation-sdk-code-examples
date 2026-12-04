package io.temporal.docs.designpatterns.childworkflows;

import io.temporal.docs.designpatterns.childworkflows.ChildWorkflows.ChildWorkflow;
import io.temporal.workflow.Async;
import io.temporal.workflow.Promise;
import io.temporal.workflow.Workflow;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

// @@@SNIPSTART java-pattern-child-workflows-parallel
public class ParallelParentWorkflowImpl implements ParallelParentWorkflow {
  @Override
  public String execute(List<String> items) {
    List<Promise<String>> promises = new ArrayList<>();

    for (String item : items) {
      ChildWorkflow child = Workflow.newChildWorkflowStub(ChildWorkflow.class);
      promises.add(Async.function(child::processData, item));
    }

    // Wait for all children to complete
    Promise.allOf(promises).get();

    return promises.stream()
        .map(Promise::get)
        .collect(Collectors.joining(", "));
  }
}
// @@@SNIPEND
