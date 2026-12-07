// Package updatabletimer holds the examples for the Updatable / Debounced
// Timer design pattern page on docs.temporal.io.
package updatabletimer

import (
	"time"

	"go.temporal.io/sdk/workflow"
)

// @@@SNIPSTART go-pattern-updatable-timer-helper
func sleepUntil(ctx workflow.Context, wakeUpTime time.Time, wakeUpChannel workflow.ReceiveChannel) error {
	for {
		timerCtx, cancelTimer := workflow.WithCancel(ctx)
		duration := wakeUpTime.Sub(workflow.Now(ctx))
		if duration <= 0 {
			cancelTimer()
			break
		}
		timer := workflow.NewTimer(timerCtx, duration)

		selector := workflow.NewSelector(ctx)
		timerFired := false

		selector.AddFuture(timer, func(f workflow.Future) {
			timerFired = true
		})

		selector.AddReceive(wakeUpChannel, func(c workflow.ReceiveChannel, more bool) {
			c.Receive(ctx, &wakeUpTime)
			// Cancel the current timer so it can be recreated with the new deadline
			cancelTimer()
		})

		selector.Select(ctx)

		if timerFired {
			break // Timer expired
		}
		// Signal received with new wakeUpTime, loop to recalculate
	}
	return nil
}

// @@@SNIPEND
