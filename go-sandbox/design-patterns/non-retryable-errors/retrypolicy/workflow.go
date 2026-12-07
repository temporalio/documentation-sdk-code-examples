package orders

import (
	"errors"
	"fmt"
	"time"

	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/workflow"
)

func OrderWorkflow(ctx workflow.Context, orderID string) (string, error) {
	// @@@SNIPSTART go-pattern-non-retryable-errors-policy-workflow
	ao := workflow.ActivityOptions{
		StartToCloseTimeout: 10 * time.Second,
		RetryPolicy: &temporal.RetryPolicy{
			NonRetryableErrorTypes: []string{"OrderNotFoundError", "ValidationError"},
		},
	}
	ctx = workflow.WithActivityOptions(ctx, ao)
	// @@@SNIPEND

	// @@@SNIPSTART go-pattern-non-retryable-errors-handling
	var result string
	err := workflow.ExecuteActivity(ctx, ProcessOrder, orderID).Get(ctx, &result)
	if err != nil {
		var appErr *temporal.ApplicationError
		if errors.As(err, &appErr) {
			switch appErr.Type() {
			case "ValidationError":
				return "", fmt.Errorf("order rejected: %w", appErr)
			case "OrderNotFoundError":
				return "", fmt.Errorf("order not found: %w", appErr)
			}
		}
		return "", err
	}
	// @@@SNIPEND
	return result, nil
}
