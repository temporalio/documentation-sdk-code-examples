package io.temporal.docs.designpatterns.requestresponse;

import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.UpdateMethod;
import io.temporal.workflow.UpdateValidatorMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.util.List;

// @@@SNIPSTART java-pattern-request-response-via-updates-workflow-interface
@WorkflowInterface
public interface TaskWorkflow {
  @WorkflowMethod
  void run();

  @UpdateMethod
  AssignmentResult assignTask(String taskName);

  @UpdateValidatorMethod(updateName = "assignTask")
  void validateAssignTask(String taskName);

  @QueryMethod
  List<String> getTasks();
}
// @@@SNIPEND
