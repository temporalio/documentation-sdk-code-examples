package periodicsequence

import "go.temporal.io/sdk/workflow"

// @@@SNIPSTART go-pattern-polling-periodic-parent
func PeriodicPollingWorkflow(ctx workflow.Context) (string, error) {
	cwo := workflow.ChildWorkflowOptions{
		WorkflowID: "ChildWorkflowPoll",
	}
	ctx = workflow.WithChildOptions(ctx, cwo)

	var result string
	err := workflow.ExecuteChildWorkflow(ctx, PollingChildWorkflow, 5).Get(ctx, &result)
	return result, err
}

// @@@SNIPEND
