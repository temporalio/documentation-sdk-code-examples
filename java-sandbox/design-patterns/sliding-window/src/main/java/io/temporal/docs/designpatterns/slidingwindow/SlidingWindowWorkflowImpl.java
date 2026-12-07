package io.temporal.docs.designpatterns.slidingwindow;

// @@@SNIPSTART java-pattern-sliding-window-parent
import io.temporal.api.enums.v1.ParentClosePolicy;
import io.temporal.workflow.Async;
import io.temporal.workflow.ChildWorkflowOptions;
import io.temporal.workflow.Workflow;
import java.util.List;

public class SlidingWindowWorkflowImpl implements SlidingWindowWorkflow {
  // Live in-flight count: +1 per start, -1 per completion signal, carried across
  // runs. An instance field (not a run() local) because the signal handler is a
  // separate method and completions can signal before run() starts.
  private int active = 0;
  // Total records completed across all runs, carried over via Continue-as-New.
  private int totalProcessed = 0;

  @Override
  public void recordCompleted(String recordId) {
    active--;
    totalProcessed++;
  }

  @Override
  public int run(SlidingWindowInput input) {
    // Use += so completions that signal before run() starts are preserved.
    this.totalProcessed += input.totalProcessed;
    this.active += input.active;
    int windowSize = input.windowSize > 0 ? input.windowSize : Shared.WINDOW_SIZE;
    List<String> recordIds = input.recordIds;
    String parentId = Workflow.getInfo().getWorkflowId();
    int nextIndex = input.startIndex;
    // Children started in this run; triggers Continue-as-New once it hits windowSize.
    int dispatched = 0;

    // Slide the window: keep it full, starting one child per free slot. The first
    // (windowSize - active) slots are already free, so those children start without
    // waiting; after that, each start waits for an in-flight child to free a slot.
    while (nextIndex < recordIds.size()) {
      // Backpressure: block until the window has a free slot.
      Workflow.await(() -> active < windowSize);

      String recordId = recordIds.get(nextIndex);
      ChildWorkflowOptions opts =
          ChildWorkflowOptions.newBuilder()
              .setWorkflowId(parentId + "/record-" + recordId)
              .setTaskQueue(Shared.TASK_QUEUE)
              .setParentClosePolicy(ParentClosePolicy.PARENT_CLOSE_POLICY_ABANDON)
              .build();
      RecordProcessorWorkflow child =
          Workflow.newChildWorkflowStub(RecordProcessorWorkflow.class, opts);
      Async.procedure(child::run, recordId);
      // Wait until the child has started before counting it (and before any
      // Continue-as-New, which would otherwise race child startup).
      Workflow.getWorkflowExecution(child).get();
      nextIndex++;
      dispatched++;
      active++;

      // Once this run has filled the window with fresh children, Continue-as-New
      // so history stays bounded. Carry active so the next run knows how many
      // children will still signal it.
      if (dispatched >= windowSize) {
        Workflow.newContinueAsNewStub(SlidingWindowWorkflow.class)
            .run(
                new SlidingWindowInput(
                    recordIds, windowSize, nextIndex, this.totalProcessed, active));
        return 0; // unreachable; Continue-as-New throws
      }
    }

    // Wait for all remaining in-flight children to complete.
    Workflow.await(() -> active == 0);
    return this.totalProcessed;
  }
}
// @@@SNIPEND
