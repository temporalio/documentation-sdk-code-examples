package io.temporal.docs.designpatterns.fanoutchildworkflows;

// @@@SNIPSTART java-pattern-fanout-child-workflows-parent
import io.temporal.workflow.Async;
import io.temporal.workflow.ChildWorkflowOptions;
import io.temporal.workflow.Promise;
import io.temporal.workflow.Workflow;
import java.util.ArrayList;
import java.util.List;

public class FanOutWorkflowImpl implements FanOutWorkflow {
  @Override
  public int run(int totalRecords, int chunkSize) {
    if (chunkSize <= 0) chunkSize = Shared.CHUNK_SIZE;

    List<Promise<Integer>> promises = new ArrayList<>();
    String parentId = Workflow.getInfo().getWorkflowId();

    for (int offset = 0; offset < totalRecords; offset += chunkSize) {
      int length = Math.min(chunkSize, totalRecords - offset);
      ChildWorkflowOptions opts =
          ChildWorkflowOptions.newBuilder()
              .setWorkflowId(parentId + "/batch-" + offset)
              .setTaskQueue(Shared.TASK_QUEUE)
              .build();
      RecordBatchWorkflow child = Workflow.newChildWorkflowStub(RecordBatchWorkflow.class, opts);
      promises.add(Async.function(child::run, offset, length));
    }

    int total = 0;
    for (Promise<Integer> p : promises) {
      total += p.get();
    }
    return total;
  }
}
// @@@SNIPEND
