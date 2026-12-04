package parallelexecution

// @@@SNIPSTART go-pattern-parallel-execution-batch
import (
	"time"

	"go.temporal.io/sdk/workflow"
)

func ProcessBatch(ctx workflow.Context, items []string, maxParallel int) ([]string, error) {
	ao := workflow.ActivityOptions{
		StartToCloseTimeout: 30 * time.Second,
	}
	ctx = workflow.WithActivityOptions(ctx, ao)

	var results []string

	for i := 0; i < len(items); i += maxParallel {
		end := i + maxParallel
		if end > len(items) {
			end = len(items)
		}
		batch := items[i:end]

		futures := make([]workflow.Future, len(batch))
		for j, item := range batch {
			futures[j] = workflow.ExecuteActivity(ctx, Process, item)
		}

		for _, future := range futures {
			var result string
			if err := future.Get(ctx, &result); err != nil {
				return nil, err
			}
			results = append(results, result)
		}
	}

	return results, nil
}

// @@@SNIPEND
