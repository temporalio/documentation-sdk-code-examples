package delayedcallback

import (
	"time"

	"go.temporal.io/sdk/workflow"
)

// JobWorkflow runs SubmitJob and returns whatever the callback completes it with.
func JobWorkflow(ctx workflow.Context, input JobInput) (string, error) {
	ctx = workflow.WithActivityOptions(ctx, workflow.ActivityOptions{StartToCloseTimeout: time.Hour})
	var result string
	err := workflow.ExecuteActivity(ctx, SubmitJob, input).Get(ctx, &result)
	return result, err
}
