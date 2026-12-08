package eagerworkflowstart

import (
	"time"

	"go.temporal.io/sdk/workflow"
)

func TransactionWorkflow(ctx workflow.Context, req TransactionRequest) (Transaction, error) {
	// Local Activities keep the whole Workflow in one Workflow Task.
	ctx = workflow.WithLocalActivityOptions(ctx, workflow.LocalActivityOptions{
		ScheduleToCloseTimeout: 5 * time.Second,
	})
	var tx Transaction
	if err := workflow.ExecuteLocalActivity(ctx, ValidateTransaction, req).Get(ctx, &tx); err != nil {
		return Transaction{}, err
	}
	err := workflow.ExecuteLocalActivity(ctx, SettleTransaction, tx).Get(ctx, &tx)
	return tx, err
}
