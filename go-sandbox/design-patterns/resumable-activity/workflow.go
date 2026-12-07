// @@@SNIPSTART go-pattern-resumable-activity-workflow
package transfer

import (
	"fmt"
	"time"

	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/workflow"
)

type TransferInput struct {
	FromAccount string
	ToAccount   string
	Amount      float64
}

func TransferWorkflow(ctx workflow.Context, input TransferInput) (string, error) {
	status := "PENDING"
	if err := workflow.SetQueryHandler(ctx, "getStatus", func() (string, error) {
		return status, nil
	}); err != nil {
		return "", err
	}

	correctionCh := workflow.GetSignalChannel(ctx, "retryWithCorrection")
	approvalCh := workflow.GetSignalChannel(ctx, "approve")

	ao := workflow.ActivityOptions{
		StartToCloseTimeout: 30 * time.Second,
		RetryPolicy:         &temporal.RetryPolicy{MaximumAttempts: 3},
	}
	actCtx := workflow.WithActivityOptions(ctx, ao)

	account := input.ToAccount
	correctionCount := 0
	for {
		status = "TRANSFERRING"
		err := workflow.ExecuteActivity(actCtx, ExecuteTransfer, TransferInput{
			FromAccount: input.FromAccount,
			ToAccount:   account,
			Amount:      input.Amount,
		}).Get(actCtx, nil)

		if err == nil {
			break // Activity succeeded — exit the correction loop
		}

		correctionCount++
		if correctionCount > 5 { // for long correction cycles, consider Continue As New
			status = "FAILED"
			_ = workflow.UpsertSearchAttributes(ctx, map[string]interface{}{"TransferStatus": status})
			return "", err
		}
		status = "AWAITING_CORRECTION"
		_ = workflow.UpsertSearchAttributes(ctx, map[string]interface{}{"TransferStatus": status})
		workflow.GetLogger(ctx).Warn("Transfer failed — waiting for account correction",
			"to_account", account)

		// Park until the admin sends a correction signal
		var corrected string
		_ = workflow.Await(ctx, func() bool {
			return correctionCh.ReceiveAsync(&corrected)
		})
		account = corrected
	}

	status = "AWAITING_APPROVAL"
	var approved bool
	_ = workflow.Await(ctx, func() bool {
		return approvalCh.ReceiveAsync(&approved)
	})

	if approved {
		status = "COMPLETED"
		return fmt.Sprintf("Transfer of %.2f to %s completed", input.Amount, account), nil
	}
	status = "REJECTED"
	return "Transfer rejected by client", nil
}

// @@@SNIPEND
