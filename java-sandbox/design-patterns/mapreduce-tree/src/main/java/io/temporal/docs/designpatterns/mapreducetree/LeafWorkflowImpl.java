package io.temporal.docs.designpatterns.mapreducetree;

// @@@SNIPSTART java-pattern-mapreduce-tree-leaf
import io.temporal.activity.ActivityOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.util.List;

public class LeafWorkflowImpl implements LeafWorkflow {
  private final Activities activities =
      Workflow.newActivityStub(
          Activities.class,
          ActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofSeconds(30)).build());

  @Override
  public void run(String record, String parentWorkflowId) {
    String result = activities.processLeaf(record);
    // Signal result back to parent node.
    Workflow.newUntypedExternalWorkflowStub(parentWorkflowId)
        .signal(Shared.RESULT_SIGNAL, record, List.of(result));
  }
}
// @@@SNIPEND
