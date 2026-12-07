package updatabletimer

import (
	"time"

	"go.temporal.io/sdk/workflow"
)

// @@@SNIPSTART go-pattern-updatable-timer-multi-extension
func MultiExtensionApprovalWorkflow(ctx workflow.Context, initialDeadline time.Time) (string, error) {
	approved := false
	rejected := false
	wakeUpTime := initialDeadline
	wakeUpChannel := workflow.NewChannel(ctx)

	// Listen for approval signal
	workflow.Go(ctx, func(ctx workflow.Context) {
		ch := workflow.GetSignalChannel(ctx, "approve")
		ch.Receive(ctx, nil)
		approved = true
	})

	// Listen for deadline extension signals
	workflow.Go(ctx, func(ctx workflow.Context) {
		ch := workflow.GetSignalChannel(ctx, "extendDeadline")
		for {
			var newDeadline time.Time
			ch.Receive(ctx, &newDeadline)
			if !approved && !rejected {
				wakeUpChannel.Send(ctx, newDeadline)
			}
		}
	})

	// Block on the updatable timer
	_ = sleepUntil(ctx, wakeUpTime, wakeUpChannel)

	if !approved {
		rejected = true
	}

	if rejected {
		return "REJECTED", nil
	}
	return "APPROVED", nil
}

// @@@SNIPEND
