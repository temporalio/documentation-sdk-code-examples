package io.temporal.docs.designpatterns.mapreducetree;

// @@@SNIPSTART java-pattern-mapreduce-tree-node
import io.temporal.api.enums.v1.ParentClosePolicy;
import io.temporal.failure.ApplicationFailure;
import io.temporal.workflow.Async;
import io.temporal.workflow.ChildWorkflowOptions;
import io.temporal.workflow.ExternalWorkflowStub;
import io.temporal.workflow.Workflow;
import java.util.ArrayList;
import java.util.List;

public class NodeWorkflowImpl implements NodeWorkflow {
  private final List<String> collected = new ArrayList<>();
  private int received = 0;

  @Override
  public void nodeResult(String id, List<String> results) {
    collected.addAll(results);
    received++;
  }

  @Override
  public List<String> run(List<String> records, int depth, String parentWorkflowId) {
    if (depth > Shared.MAX_DEPTH) {
      // An ApplicationFailure fails the Workflow. Other exceptions fail the Workflow
      // Task, which retries without end.
      throw ApplicationFailure.newNonRetryableFailure(
          "Tree depth exceeded " + Shared.MAX_DEPTH, "TreeDepthExceeded");
    }

    String myId = Workflow.getInfo().getWorkflowId();
    int expected;

    // A child completes after its Signal reaches this Node, and this Node can close as
    // soon as the last Signal arrives. Abandon children so closing doesn't terminate them.
    if (records.size() <= Shared.LEAF_THRESHOLD) {
      for (String record : records) {
        ChildWorkflowOptions opts =
            ChildWorkflowOptions.newBuilder()
                .setWorkflowId(myId + "/leaf-" + record)
                .setTaskQueue(Shared.TASK_QUEUE)
                .setParentClosePolicy(ParentClosePolicy.PARENT_CLOSE_POLICY_ABANDON)
                .build();
        LeafWorkflow leaf = Workflow.newChildWorkflowStub(LeafWorkflow.class, opts);
        Async.procedure(leaf::run, record, myId);
      }
      expected = records.size();
    } else {
      int mid = records.size() / 2;
      List<List<String>> chunks =
          List.of(records.subList(0, mid), records.subList(mid, records.size()));
      for (int i = 0; i < chunks.size(); i++) {
        ChildWorkflowOptions opts =
            ChildWorkflowOptions.newBuilder()
                .setWorkflowId(String.format("%s/node-d%d-%d", myId, depth + 1, i))
                .setTaskQueue(Shared.TASK_QUEUE)
                .setParentClosePolicy(ParentClosePolicy.PARENT_CLOSE_POLICY_ABANDON)
                .build();
        NodeWorkflow child = Workflow.newChildWorkflowStub(NodeWorkflow.class, opts);
        Async.function(child::run, chunks.get(i), depth + 1, myId);
      }
      expected = chunks.size();
    }

    final int exp = expected;
    Workflow.await(() -> received >= exp);

    if (parentWorkflowId != null && !parentWorkflowId.isEmpty()) {
      ExternalWorkflowStub parent = Workflow.newUntypedExternalWorkflowStub(parentWorkflowId);
      parent.signal(Shared.RESULT_SIGNAL, myId, new ArrayList<>(collected));
    }

    return collected;
  }
}
// @@@SNIPEND
