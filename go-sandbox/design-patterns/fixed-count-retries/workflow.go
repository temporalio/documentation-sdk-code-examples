// @@@SNIPSTART go-pattern-fixed-count-retries-capped
package payments

import (
	"errors"
	"time"

	enumspb "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/workflow"
)

func PaymentWorkflow(ctx workflow.Context, orderID string) (string, error) {
	ao := workflow.ActivityOptions{
		StartToCloseTimeout: 10 * time.Second,
		RetryPolicy: &temporal.RetryPolicy{
			MaximumAttempts: 3,
		},
	}
	ctx = workflow.WithActivityOptions(ctx, ao)

	var result string
	err := workflow.ExecuteActivity(ctx, ChargePaymentAPI, orderID).Get(ctx, &result)
	if err != nil {
		var actErr *temporal.ActivityError
		if errors.As(err, &actErr) && actErr.RetryState() == enumspb.RETRY_STATE_MAXIMUM_ATTEMPTS_REACHED {
			// All retries exhausted — handle the failure here.
			// Options: alert on-call, trigger a compensation activity, or escalate to a human.
			workflow.GetLogger(ctx).Error("Payment failed: all 3 attempts exhausted",
				"orderID", orderID)
		}
		return "", err
	}
	return result, nil
}

// @@@SNIPEND
