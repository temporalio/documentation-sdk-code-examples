package eventaccumulator

import (
	"sort"
	"time"

	"go.temporal.io/sdk/workflow"
)

// @@@SNIPSTART go-pattern-event-accumulator-workflow
func AccumulatorWorkflow(ctx workflow.Context, bucketKey string, items []OrderItem, seenKeys []string) (string, error) {
	seenSet := make(map[string]bool)
	for _, k := range seenKeys {
		seenSet[k] = true
	}
	accumulated := append([]OrderItem{}, items...)

	addItemCh := workflow.GetSignalChannel(ctx, "add-item")
	flushCh := workflow.GetSignalChannel(ctx, "flush")
	flushRequested := false

	for {
		// Drain any signals buffered before this iteration
		for {
			var item OrderItem
			if !addItemCh.ReceiveAsync(&item) {
				break
			}
			if item.OrderID == bucketKey && !seenSet[item.ItemID] {
				seenSet[item.ItemID] = true
				accumulated = append(accumulated, item)
			}
		}
		var voidFlush interface{}
		if flushCh.ReceiveAsync(&voidFlush) {
			flushRequested = true
		}
		if flushRequested {
			break
		}
		if workflow.GetInfo(ctx).GetContinueAsNewSuggested() {
			keys := make([]string, 0, len(seenSet))
			for k := range seenSet {
				keys = append(keys, k)
			}
			sort.Strings(keys) // deterministic order for replay
			return "", workflow.NewContinueAsNewError(ctx, AccumulatorWorkflow, bucketKey, accumulated, keys)
		}

		// Sliding window: wait for a signal or let the inactivity timer fire
		timedOut := false
		timerCtx, cancelTimer := workflow.WithCancel(ctx)
		timer := workflow.NewTimer(timerCtx, maxAwaitTime)
		selector := workflow.NewSelector(ctx)
		selector.AddFuture(timer, func(f workflow.Future) { timedOut = true })
		selector.AddReceive(addItemCh, func(c workflow.ReceiveChannel, _ bool) {
			var item OrderItem
			c.Receive(ctx, &item)
			if item.OrderID == bucketKey && !seenSet[item.ItemID] {
				seenSet[item.ItemID] = true
				accumulated = append(accumulated, item)
			}
		})
		selector.AddReceive(flushCh, func(c workflow.ReceiveChannel, _ bool) {
			var void interface{}
			c.Receive(ctx, &void)
			flushRequested = true
		})
		selector.Select(ctx)
		cancelTimer() // no-op if timer already fired; cancels timer if a signal arrived

		if timedOut || flushRequested {
			break
		}
	}

	ao := workflow.ActivityOptions{StartToCloseTimeout: 10 * time.Second}
	actCtx := workflow.WithActivityOptions(ctx, ao)
	var result string
	if err := workflow.ExecuteActivity(actCtx, ProcessItems, bucketKey, accumulated).Get(ctx, &result); err != nil {
		return "", err
	}
	workflow.GetLogger(ctx).Info("Processed order batch", "bucketKey", bucketKey, "count", len(accumulated))
	return result, nil
}

// @@@SNIPEND
