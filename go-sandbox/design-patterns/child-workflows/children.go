// Package childworkflows holds the Child Workflow examples for the Child
// Workflows design pattern page on docs.temporal.io.
package childworkflows

import (
	"time"

	"go.temporal.io/sdk/workflow"
)

// Order is the input to the conditional parent and its Child Workflows.
type Order struct {
	ID               string  `json:"id"`
	RequiresApproval bool    `json:"requiresApproval"`
	Amount           float64 `json:"amount"`
}

// ApprovalLimit is the largest order amount ApprovalWorkflow approves.
const ApprovalLimit = 1000

// LongRunningDuration is how long LongRunningChildWorkflow runs.
const LongRunningDuration = time.Hour

// ChildWorkflow processes one input and returns the result.
func ChildWorkflow(ctx workflow.Context, input string) (string, error) {
	return "processed " + input, nil
}

// LongRunningChildWorkflow keeps running after its parent completes.
func LongRunningChildWorkflow(ctx workflow.Context, data string) (string, error) {
	if err := workflow.Sleep(ctx, LongRunningDuration); err != nil {
		return "", err
	}
	return "finished " + data, nil
}

// ApprovalWorkflow approves orders up to ApprovalLimit.
func ApprovalWorkflow(ctx workflow.Context, order Order) (bool, error) {
	return order.Amount <= ApprovalLimit, nil
}

// FulfillmentWorkflow fulfills an order.
func FulfillmentWorkflow(ctx workflow.Context, order Order) (string, error) {
	return "Order " + order.ID + " fulfilled", nil
}
