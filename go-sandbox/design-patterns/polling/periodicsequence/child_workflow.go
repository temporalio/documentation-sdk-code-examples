package periodicsequence

import (
	"time"

	"go.temporal.io/sdk/workflow"
)

// @@@SNIPSTART go-pattern-polling-periodic-child
func PollingChildWorkflow(ctx workflow.Context, pollingIntervalSeconds int) (string, error) {
	ao := workflow.ActivityOptions{
		StartToCloseTimeout: 10 * time.Second,
	}
	ctx = workflow.WithActivityOptions(ctx, ao)

	maxAttempts := 10
	for i := 0; i < maxAttempts; i++ {
		var result string
		err := workflow.ExecuteActivity(ctx, DoPoll).Get(ctx, &result)
		if err != nil {
			return "", err
		}

		if result == "COMPLETED" {
			return result, nil
		}

		if err := workflow.Sleep(ctx, time.Duration(pollingIntervalSeconds)*time.Second); err != nil {
			return "", err
		}
	}

	// Continue-as-new to prevent unbounded history
	return "", workflow.NewContinueAsNewError(ctx, PollingChildWorkflow, pollingIntervalSeconds)
}

// @@@SNIPEND
