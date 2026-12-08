package localactivities

// @@@SNIPSTART go-pattern-local-activities-workflow
import (
	"time"

	"go.temporal.io/sdk/workflow"
)

func TransactionWorkflow(ctx workflow.Context, req TransactionRequest) (Transaction, error) {
	localCtx := workflow.WithLocalActivityOptions(ctx, workflow.LocalActivityOptions{
		ScheduleToCloseTimeout: 10 * time.Second,
	})

	// All three activities run in-process — no server round-trips.
	var tx Transaction
	if err := workflow.ExecuteLocalActivity(localCtx, ValidateTransaction, req).Get(localCtx, &tx); err != nil {
		return Transaction{}, err
	}
	if err := workflow.ExecuteLocalActivity(localCtx, ReserveFunds, tx).Get(localCtx, &tx); err != nil {
		return Transaction{}, err
	}
	if err := workflow.ExecuteLocalActivity(localCtx, SettleTransaction, tx).Get(localCtx, &tx); err != nil {
		return Transaction{}, err
	}
	return tx, nil
}

// @@@SNIPEND
