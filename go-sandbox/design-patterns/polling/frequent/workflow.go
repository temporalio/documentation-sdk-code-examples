package frequent

import (
	"time"

	"go.temporal.io/sdk/workflow"
)

// @@@SNIPSTART go-pattern-polling-frequent-workflow
func FrequentPollingWorkflow(ctx workflow.Context) (string, error) {
	ao := workflow.ActivityOptions{
		StartToCloseTimeout: 60 * time.Second,
		HeartbeatTimeout:    2 * time.Second,
	}
	ctx = workflow.WithActivityOptions(ctx, ao)

	var result string
	err := workflow.ExecuteActivity(ctx, DoPoll).Get(ctx, &result)
	return result, err
}

// @@@SNIPEND
