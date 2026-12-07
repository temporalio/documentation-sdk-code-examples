package delayedretry

import (
	"time"

	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/workflow"
)

// @@@SNIPSTART go-pattern-delayed-retry-workflow
func ApiWorkflow(ctx workflow.Context, endpoint string) (string, error) {
	ao := workflow.ActivityOptions{
		StartToCloseTimeout: 10 * time.Second,
		RetryPolicy: &temporal.RetryPolicy{
			InitialInterval:    time.Second,
			BackoffCoefficient: 2.0,
			MaximumAttempts:    10,
		},
	}
	ctx = workflow.WithActivityOptions(ctx, ao)

	var result string
	err := workflow.ExecuteActivity(ctx, CallApi, endpoint).Get(ctx, &result)
	return result, err
}

// @@@SNIPEND

// ProcessWorkflow runs Process with the same RetryPolicy as ApiWorkflow.
func ProcessWorkflow(ctx workflow.Context, input string) (string, error) {
	ctx = workflow.WithActivityOptions(ctx, workflow.ActivityOptions{
		StartToCloseTimeout: 10 * time.Second,
		RetryPolicy: &temporal.RetryPolicy{
			InitialInterval:    time.Second,
			BackoffCoefficient: 2.0,
			MaximumAttempts:    10,
		},
	})
	var result string
	err := workflow.ExecuteActivity(ctx, Process, input).Get(ctx, &result)
	return result, err
}
