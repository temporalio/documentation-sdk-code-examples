package saga

import (
	"fmt"
	"time"

	"go.temporal.io/sdk/workflow"
)

// @@@SNIPSTART go-pattern-saga-pattern-workflow
func OpenAccount(ctx workflow.Context, req OpenAccountRequest) (result string, err error) {
	ctx = workflow.WithActivityOptions(ctx, workflow.ActivityOptions{
		StartToCloseTimeout: 10 * time.Second,
	})

	// Compensation Activities, in the order they were registered.
	var compensations []any

	// On failure or cancellation, run the compensations in reverse order.
	defer func() {
		if err == nil {
			return
		}
		// A disconnected context keeps the Activity options but not the
		// cancellation, so compensations still run after the Workflow is canceled.
		compensateCtx, _ := workflow.NewDisconnectedContext(ctx)
		for i := len(compensations) - 1; i >= 0; i-- {
			compErr := workflow.ExecuteActivity(compensateCtx, compensations[i], req).Get(compensateCtx, nil)
			if compErr != nil {
				// Log the failure and keep compensating. The original error is still returned.
				workflow.GetLogger(ctx).Error("Compensation failed", "Error", compErr)
			}
		}
	}()

	// Step 1: CreateAccount has no compensation. Leaving an empty account
	// stub on later failure is acceptable.
	if err = workflow.ExecuteActivity(ctx, CreateAccount, req).Get(ctx, nil); err != nil {
		return "", err
	}

	// Register compensation for Step 2 BEFORE execution
	compensations = append(compensations, ClearPostalAddresses)
	if err = workflow.ExecuteActivity(ctx, AddAddress, req).Get(ctx, nil); err != nil {
		return "", err
	}

	// Register compensation for Step 3 BEFORE execution
	compensations = append(compensations, RemoveClient)
	if err = workflow.ExecuteActivity(ctx, AddClient, req).Get(ctx, nil); err != nil {
		return "", err
	}

	// Register compensation for Step 4 BEFORE execution
	compensations = append(compensations, DisconnectBankAccounts)
	if err = workflow.ExecuteActivity(ctx, AddBankAccount, req).Get(ctx, nil); err != nil {
		return "", err
	}

	return fmt.Sprintf("Account %s opened", req.AccountID), nil
}

// @@@SNIPEND
