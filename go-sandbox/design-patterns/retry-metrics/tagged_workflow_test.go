package downstream_test

import (
	"time"

	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/workflow"

	downstream "my-org/quickstart/design-patterns/retry-metrics"
)

// taggedWorkflow runs the tagged Activity with retries every second.
func taggedWorkflow(ctx workflow.Context, endpoint string) (string, error) {
	ctx = workflow.WithActivityOptions(ctx, workflow.ActivityOptions{
		StartToCloseTimeout: 30 * time.Second,
		RetryPolicy:         &temporal.RetryPolicy{InitialInterval: time.Second, BackoffCoefficient: 1},
	})
	var result string
	err := workflow.ExecuteActivity(ctx, downstream.CallDownstreamServiceWithTags, endpoint).Get(ctx, &result)
	return result, err
}
