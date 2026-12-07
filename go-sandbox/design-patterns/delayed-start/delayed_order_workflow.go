package delayedstart

import "go.temporal.io/sdk/workflow"

// @@@SNIPSTART go-pattern-delayed-start-cancellable
func DelayedOrderWorkflow(ctx workflow.Context, orderID string) error {
	logger := workflow.GetLogger(ctx)
	cancelled := false
	status := "SCHEDULED"

	// Register Signal handler for cancellation
	cancelCh := workflow.GetSignalChannel(ctx, "cancel")
	// Drain any pending signals without blocking
	for {
		var signal interface{}
		ok := cancelCh.ReceiveAsync(&signal)
		if !ok {
			break
		}
		cancelled = true
	}

	// Register Query handler for status
	err := workflow.SetQueryHandler(ctx, "getStatus", func() (string, error) {
		return status, nil
	})
	if err != nil {
		return err
	}

	if cancelled {
		status = "CANCELLED"
		logger.Info("Order cancelled before processing", "orderId", orderID)
		return nil
	}

	status = "PROCESSING"
	// Process order logic
	status = "COMPLETED"
	return nil
}

// @@@SNIPEND
