package updatabletimer

import (
	"time"

	"go.temporal.io/sdk/workflow"
)

// @@@SNIPSTART go-pattern-updatable-timer-approval
func ApprovalWorkflow(ctx workflow.Context, approvalDeadline time.Time) (string, error) {
	logger := workflow.GetLogger(ctx)
	status := "PENDING"
	approved := false

	// Listen for the approve signal in a goroutine
	workflow.Go(ctx, func(ctx workflow.Context) {
		ch := workflow.GetSignalChannel(ctx, "approve")
		ch.Receive(ctx, nil)
		approved = true
	})

	// Wait for approval or timeout
	duration := approvalDeadline.Sub(workflow.Now(ctx))
	ok, _ := workflow.AwaitWithTimeout(ctx, duration, func() bool {
		return approved
	})

	if ok {
		status = "APPROVED"
	} else {
		status = "REJECTED"
	}

	logger.Info("Approval workflow completed", "status", status)
	return status, nil
}

// @@@SNIPEND
