// @@@SNIPSTART go-pattern-activity-dependency-injection-workflow
package activitydependencyinjection

import (
	"time"

	"go.temporal.io/sdk/workflow"
)

func PaymentWorkflow(ctx workflow.Context, orderID string, amount int, email string) error {
	ao := workflow.ActivityOptions{
		StartToCloseTimeout: 30 * time.Second,
	}
	ctx = workflow.WithActivityOptions(ctx, ao)

	// Use a nil struct pointer to reference Activity methods.
	// This provides compile-time type safety without instantiating the struct.
	var a *Activities
	var receiptID string
	err := workflow.ExecuteActivity(ctx, a.ChargeCustomer, orderID, amount).Get(ctx, &receiptID)
	if err != nil {
		return err
	}

	return workflow.ExecuteActivity(ctx, a.SendReceipt, email, receiptID).Get(ctx, nil)
}

// @@@SNIPEND
