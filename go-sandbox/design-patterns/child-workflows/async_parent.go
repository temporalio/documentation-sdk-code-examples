package childworkflows

// @@@SNIPSTART go-pattern-child-workflows-async
import (
	enumspb "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/workflow"
)

func AsyncParentWorkflow(ctx workflow.Context, input string) (string, error) {
	cwo := workflow.ChildWorkflowOptions{
		ParentClosePolicy: enumspb.PARENT_CLOSE_POLICY_ABANDON,
	}
	ctx = workflow.WithChildOptions(ctx, cwo)

	childFuture := workflow.ExecuteChildWorkflow(ctx, ChildWorkflow, input)

	var childWE workflow.Execution
	if err := childFuture.GetChildWorkflowExecution().Get(ctx, &childWE); err != nil {
		return "", err
	}

	return childWE.ID, nil
}

// @@@SNIPEND
