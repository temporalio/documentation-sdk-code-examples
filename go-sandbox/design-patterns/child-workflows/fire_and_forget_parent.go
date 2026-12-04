package childworkflows

// @@@SNIPSTART go-pattern-child-workflows-fire-and-forget
import (
	enumspb "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/workflow"
)

func FireAndForgetParentWorkflow(ctx workflow.Context, data string) error {
	cwo := workflow.ChildWorkflowOptions{
		ParentClosePolicy: enumspb.PARENT_CLOSE_POLICY_ABANDON,
	}
	ctx = workflow.WithChildOptions(ctx, cwo)

	childFuture := workflow.ExecuteChildWorkflow(ctx, LongRunningChildWorkflow, data)

	// Wait for child to start before parent completes
	if err := childFuture.GetChildWorkflowExecution().Get(ctx, nil); err != nil {
		return err
	}

	// Parent completes, child continues independently
	return nil
}

// @@@SNIPEND
