package childworkflows

// @@@SNIPSTART go-pattern-child-workflows-sync
import "go.temporal.io/sdk/workflow"

func ParentWorkflow(ctx workflow.Context, input string) (string, error) {
	cwo := workflow.ChildWorkflowOptions{}
	ctx = workflow.WithChildOptions(ctx, cwo)

	// Synchronous call - blocks until child completes
	var result string
	err := workflow.ExecuteChildWorkflow(ctx, ChildWorkflow, input).Get(ctx, &result)
	if err != nil {
		return "", err
	}

	return "Parent received: " + result, nil
}

// @@@SNIPEND
