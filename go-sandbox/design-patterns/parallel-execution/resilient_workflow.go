package parallelexecution

// @@@SNIPSTART go-pattern-parallel-execution-error-handling
import (
	"time"

	"go.temporal.io/sdk/workflow"
)

type Result struct {
	Item   string `json:"item"`
	Output string `json:"output,omitempty"`
	Error  string `json:"error,omitempty"`
}

func ProcessWithErrorHandling(ctx workflow.Context, items []string) ([]Result, error) {
	ao := workflow.ActivityOptions{
		StartToCloseTimeout: 30 * time.Second,
	}
	ctx = workflow.WithActivityOptions(ctx, ao)

	futures := make([]workflow.Future, len(items))
	for i, item := range items {
		futures[i] = workflow.ExecuteActivity(ctx, Process, item)
	}

	results := make([]Result, len(items))
	for i, future := range futures {
		var output string
		if err := future.Get(ctx, &output); err != nil {
			results[i] = Result{Item: items[i], Error: err.Error()}
		} else {
			results[i] = Result{Item: items[i], Output: output}
		}
	}
	return results, nil
}

// @@@SNIPEND
