package earlyreturnlocal

// @@@SNIPSTART go-pattern-early-return-local-activities-workflow
import (
	"time"

	"go.temporal.io/sdk/workflow"
)

func TransactionWorkflow(ctx workflow.Context, req TransactionRequest) error {
	var tx Transaction
	var initDone bool
	var initErr error

	// Register Update handler — returns to the client as soon as Phase 1 is done.
	if err := workflow.SetUpdateHandler(ctx, "getResult",
		func(ctx workflow.Context, r TransactionRequest) (Transaction, error) {
			_ = workflow.Await(ctx, func() bool { return initDone })
			return tx, initErr
		}); err != nil {
		return err
	}

	// Phase 1: Local Activities — in-process, zero server round-trips.
	localCtx := workflow.WithLocalActivityOptions(ctx, workflow.LocalActivityOptions{
		ScheduleToCloseTimeout: 5 * time.Second,
	})
	if err := workflow.ExecuteLocalActivity(localCtx, ValidateTransaction, req).Get(localCtx, &tx); err == nil {
		initErr = workflow.ExecuteLocalActivity(localCtx, InitTransaction, tx).Get(localCtx, &tx)
	} else {
		initErr = err
	}
	initDone = true

	activityCtx := workflow.WithActivityOptions(ctx, workflow.ActivityOptions{
		StartToCloseTimeout: 30 * time.Second,
	})
	if initErr != nil {
		// Compensate only if validation produced a transaction.
		if tx.ID == "" {
			return nil
		}
		// Phase 2 (cancel): regular Activity runs in the background.
		return workflow.ExecuteActivity(activityCtx, CancelTransaction, tx).Get(activityCtx, nil)
	}
	// Phase 2 (complete): regular Activity runs in the background.
	return workflow.ExecuteActivity(activityCtx, CompleteTransaction, tx).Get(activityCtx, nil)
}

// @@@SNIPEND
