package childworkflows

// @@@SNIPSTART go-pattern-child-workflows-conditional
import "go.temporal.io/sdk/workflow"

func ConditionalParentWorkflow(ctx workflow.Context, order Order) (string, error) {
	cwo := workflow.ChildWorkflowOptions{}
	ctx = workflow.WithChildOptions(ctx, cwo)

	if order.RequiresApproval {
		var approved bool
		err := workflow.ExecuteChildWorkflow(ctx, ApprovalWorkflow, order).Get(ctx, &approved)
		if err != nil {
			return "", err
		}

		if !approved {
			return "Order rejected", nil
		}
	}

	var result string
	err := workflow.ExecuteChildWorkflow(ctx, FulfillmentWorkflow, order).Get(ctx, &result)
	if err != nil {
		return "", err
	}

	return result, nil
}

// @@@SNIPEND
