package earlyreturn

// @@@SNIPSTART go-pattern-early-return-workflow
import (
	"time"

	"go.temporal.io/sdk/workflow"
)

func Workflow(ctx workflow.Context, txRequest TransactionRequest) (*Transaction, error) {
	var tx *Transaction
	var initDone bool
	var initErr error

	// Register update handler that waits for initialization
	err := workflow.SetUpdateHandler(ctx, UpdateName,
		func(ctx workflow.Context) (*Transaction, error) {
			if err := workflow.Await(ctx, func() bool { return initDone }); err != nil {
				return nil, err
			}
			return tx, initErr
		},
	)
	if err != nil {
		return nil, err
	}

	// Phase 1: Fast synchronous initialization (local activity)
	localOpts := workflow.WithLocalActivityOptions(ctx, workflow.LocalActivityOptions{
		ScheduleToCloseTimeout: 5 * time.Second,
	})
	initErr = workflow.ExecuteLocalActivity(localOpts, txRequest.Init).Get(ctx, &tx)
	initDone = true // Signal update handler

	// Phase 2: Slow asynchronous completion
	activityCtx := workflow.WithActivityOptions(ctx, workflow.ActivityOptions{
		StartToCloseTimeout: 30 * time.Second,
	})

	if initErr != nil {
		// Cancel on initialization failure
		return nil, workflow.ExecuteActivity(activityCtx, CancelTransaction, tx).Get(ctx, nil)
	}

	// Complete on initialization success
	return tx, workflow.ExecuteActivity(activityCtx, CompleteTransaction, tx).Get(ctx, nil)
}

// @@@SNIPEND
