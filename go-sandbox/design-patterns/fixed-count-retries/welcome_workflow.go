package payments

import (
	"time"

	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/workflow"
)

// WelcomeWorkflow sends one welcome email and never retries it.
func WelcomeWorkflow(ctx workflow.Context, userID string) (string, error) {
	// @@@SNIPSTART go-pattern-fixed-count-retries-disabled
	ao := workflow.ActivityOptions{
		StartToCloseTimeout: 10 * time.Second,
		RetryPolicy: &temporal.RetryPolicy{
			MaximumAttempts: 1,
		},
	}
	// @@@SNIPEND
	ctx = workflow.WithActivityOptions(ctx, ao)

	var result string
	err := workflow.ExecuteActivity(ctx, SendWelcomeEmail, userID).Get(ctx, &result)
	return result, err
}
