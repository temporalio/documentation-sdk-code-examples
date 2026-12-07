package io.temporal.docs.designpatterns.eventaccumulator;

import io.temporal.activity.ActivityOptions;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.Workflow;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// @@@SNIPSTART java-pattern-event-accumulator-workflow
@WorkflowInterface
public interface AccumulatorWorkflow {
  @WorkflowMethod
  String accumulate(String bucketKey, List<Shared.OrderItem> items, List<String> seenKeys);

  @SignalMethod
  void addItem(Shared.OrderItem item);

  @SignalMethod
  void flush();

  class Impl implements AccumulatorWorkflow {
    private final Activities activities =
        Workflow.newActivityStub(
            Activities.class,
            ActivityOptions.newBuilder()
                .setStartToCloseTimeout(Shared.MAX_AWAIT_TIME.plusSeconds(10))
                .build());

    private final ArrayDeque<Shared.OrderItem> unprocessed = new ArrayDeque<>();
    private boolean flushRequested = false;

    @Override
    public String accumulate(
        String bucketKey, List<Shared.OrderItem> itemsInput, List<String> seenKeysInput) {
      List<Shared.OrderItem> items = new ArrayList<>(itemsInput);
      Set<String> seenSet = new HashSet<>(seenKeysInput);

      do {
        // Sliding window: wait for a signal or let the inactivity timer fire
        boolean timedOut =
            !Workflow.await(Shared.MAX_AWAIT_TIME, () -> !unprocessed.isEmpty() || flushRequested);

        // Drain and deduplicate the signal queue
        while (!unprocessed.isEmpty()) {
          Shared.OrderItem item = unprocessed.removeFirst();
          if (item.orderId().equals(bucketKey) && seenSet.add(item.itemId())) {
            items.add(item);
          }
        }

        if (timedOut || flushRequested) {
          String result = activities.processItems(bucketKey, items);
          if (unprocessed.isEmpty()) return result;
          // More signals arrived after timeout/flush — loop to process them
        }
      } while (!unprocessed.isEmpty() || !Workflow.getInfo().isContinueAsNewSuggested());

      // History growing large — continue as new, carrying accumulated state forward
      AccumulatorWorkflow continueAsNew = Workflow.newContinueAsNewStub(AccumulatorWorkflow.class);
      List<String> seenKeysList = new ArrayList<>(seenSet);
      Collections.sort(seenKeysList); // deterministic order for replay
      continueAsNew.accumulate(bucketKey, items, seenKeysList);
      return ""; // unreachable
    }

    @Override
    public void addItem(Shared.OrderItem item) {
      unprocessed.add(item);
    }

    @Override
    public void flush() {
      flushRequested = true;
    }
  }
}
// @@@SNIPEND
