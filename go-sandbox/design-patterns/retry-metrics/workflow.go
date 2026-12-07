package downstream

import (
	"time"

	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/workflow"
)

// @@@SNIPSTART go-pattern-retry-metrics-workflow
func MonitoredRetryWorkflow(ctx workflow.Context, endpoint string) (string, error) {
	ao := workflow.ActivityOptions{
		StartToCloseTimeout: 30 * time.Second,
		RetryPolicy: &temporal.RetryPolicy{
			InitialInterval:    5 * time.Second,
			BackoffCoefficient: 2.0,
			MaximumInterval:    5 * time.Minute,
			// No MaximumAttempts — retries indefinitely until success
		},
	}
	ctx = workflow.WithActivityOptions(ctx, ao)

	var result string
	err := workflow.ExecuteActivity(ctx, CallDownstreamService, endpoint).Get(ctx, &result)
	return result, err
}

// @@@SNIPEND
