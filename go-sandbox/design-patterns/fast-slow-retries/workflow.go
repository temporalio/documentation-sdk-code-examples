// @@@SNIPSTART go-pattern-fast-slow-retries-workflow
package downstream

import (
	"errors"
	"time"

	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/workflow"
)

func FastSlowRetryWorkflow(ctx workflow.Context, request string) (string, error) {
	log := workflow.GetLogger(ctx)

	// Phase 1: fast retries
	fastCtx := workflow.WithActivityOptions(ctx, workflow.ActivityOptions{
		StartToCloseTimeout: 30 * time.Second,
		RetryPolicy: &temporal.RetryPolicy{
			InitialInterval:    time.Second,
			BackoffCoefficient: 1.5,
			MaximumInterval:    30 * time.Second,
			MaximumAttempts:    10,
		},
	})

	var result string
	err := workflow.ExecuteActivity(fastCtx, CallDownstream, request).Get(fastCtx, &result)
	var activityErr *temporal.ActivityError
	if errors.As(err, &activityErr) {
		log.Warn("Fast retries exhausted — switching to slow retry phase",
			"request", request)

		// Phase 2: slow retries
		slowCtx := workflow.WithActivityOptions(ctx, workflow.ActivityOptions{
			StartToCloseTimeout: 30 * time.Second,
			RetryPolicy: &temporal.RetryPolicy{
				InitialInterval:    5 * time.Minute,
				BackoffCoefficient: 1.0,
				// MaximumAttempts defaults to 0 (unlimited)
			},
		})

		err = workflow.ExecuteActivity(slowCtx, CallDownstream, request).Get(slowCtx, &result)
	}
	return result, err
}

// @@@SNIPEND
