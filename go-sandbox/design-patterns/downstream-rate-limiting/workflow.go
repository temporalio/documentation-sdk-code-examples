package downstreamratelimiting

// @@@SNIPSTART go-pattern-downstream-rate-limiting-workflow
import (
	"time"

	"go.temporal.io/sdk/workflow"
)

func MyWorkflow(ctx workflow.Context, input string) (string, error) {
	ao := workflow.ActivityOptions{
		TaskQueue:           "rate-limited-tq",
		StartToCloseTimeout: 30 * time.Second,
	}
	ctx = workflow.WithActivityOptions(ctx, ao)

	var result string
	err := workflow.ExecuteActivity(ctx, CallApi, input).Get(ctx, &result)
	return result, err
}

// @@@SNIPEND
