package parallelexecution

// @@@SNIPSTART go-pattern-parallel-execution-basic
import (
	"time"

	"go.temporal.io/sdk/workflow"
)

func ProcessInParallel(ctx workflow.Context, items []string) ([]string, error) {
	ao := workflow.ActivityOptions{
		StartToCloseTimeout: 30 * time.Second,
	}
	ctx = workflow.WithActivityOptions(ctx, ao)

	futures := make([]workflow.Future, len(items))
	for i, item := range items {
		futures[i] = workflow.ExecuteActivity(ctx, Process, item)
	}

	results := make([]string, len(items))
	for i, future := range futures {
		if err := future.Get(ctx, &results[i]); err != nil {
			return nil, err
		}
	}
	return results, nil
}

// @@@SNIPEND
