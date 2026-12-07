package io.temporal.docs.designpatterns.requestresponse;

import io.temporal.workflow.Workflow;
import java.util.ArrayList;
import java.util.List;

// @@@SNIPSTART java-pattern-request-response-via-updates-workflow
public class TaskWorkflowImpl implements TaskWorkflow {
  public static final int MAX_TASKS = 10;
  private List<String> tasks = new ArrayList<>();

  @Override
  public void run() {
    Workflow.await(() -> false);
  }

  @Override
  public void validateAssignTask(String taskName) {
    if (tasks.size() >= MAX_TASKS) {
      throw new IllegalStateException("Task limit reached");
    }
  }

  @Override
  public AssignmentResult assignTask(String taskName) {
    String assignmentId = Workflow.randomUUID().toString();
    tasks.add(taskName);

    return new AssignmentResult(assignmentId, taskName, tasks.size());
  }

  @Override
  public List<String> getTasks() {
    return new ArrayList<>(tasks);
  }
}
// @@@SNIPEND
