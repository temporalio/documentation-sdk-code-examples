package paymentauth

import (
	"time"

	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/workflow"
)

// ShortSLAPaymentAuthWorkflow authorizes within 30 seconds, with no per-attempt timeout.
func ShortSLAPaymentAuthWorkflow(ctx workflow.Context, transactionID string) (string, error) {
	// @@@SNIPSTART go-pattern-fixed-wall-time-retries-short-sla
	ao := workflow.ActivityOptions{
		ScheduleToCloseTimeout: 30 * time.Second,
		RetryPolicy: &temporal.RetryPolicy{
			InitialInterval:    3 * time.Second,
			BackoffCoefficient: 1.5,
		},
	}
	// @@@SNIPEND
	ctx = workflow.WithActivityOptions(ctx, ao)

	var result string
	err := workflow.ExecuteActivity(ctx, AuthorizeTransaction, transactionID).Get(ctx, &result)
	return result, err
}
