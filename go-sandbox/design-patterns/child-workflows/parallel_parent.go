package childworkflows

// @@@SNIPSTART go-pattern-child-workflows-parallel
import (
	"strings"

	"go.temporal.io/sdk/workflow"
)

func ParallelParentWorkflow(ctx workflow.Context, items []string) (string, error) {
	cwo := workflow.ChildWorkflowOptions{}
	ctx = workflow.WithChildOptions(ctx, cwo)

	// Start all children - ExecuteChildWorkflow returns immediately
	var futures []workflow.ChildWorkflowFuture
	for _, item := range items {
		futures = append(futures, workflow.ExecuteChildWorkflow(ctx, ChildWorkflow, item))
	}

	// Wait for all children to complete
	var results []string
	for _, future := range futures {
		var result string
		if err := future.Get(ctx, &result); err != nil {
			return "", err
		}
		results = append(results, result)
	}

	return strings.Join(results, ", "), nil
}

// @@@SNIPEND
