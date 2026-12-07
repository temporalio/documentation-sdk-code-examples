// @@@SNIPSTART go-pattern-fixed-wall-time-retries-sla
package paymentauth

import (
	"errors"
	"time"

	enumspb "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/workflow"
)

func PaymentAuthWorkflow(ctx workflow.Context, transactionID string) (string, error) {
	ao := workflow.ActivityOptions{
		ScheduleToCloseTimeout: 2 * time.Minute,  // total budget
		StartToCloseTimeout:    30 * time.Second, // per attempt
		RetryPolicy: &temporal.RetryPolicy{
			InitialInterval:    5 * time.Second,
			BackoffCoefficient: 1.5,
			MaximumInterval:    30 * time.Second,
		},
	}
	ctx = workflow.WithActivityOptions(ctx, ao)

	var result string
	err := workflow.ExecuteActivity(ctx, AuthorizeTransaction, transactionID).Get(ctx, &result)
	if err != nil {
		// RETRY_STATE_TIMEOUT means the budget ran out, whether an attempt was still
		// running or the next retry couldn't start in time. Only the first case has
		// a schedule-to-close TimeoutError as its cause.
		var actErr *temporal.ActivityError
		if errors.As(err, &actErr) && actErr.RetryState() == enumspb.RETRY_STATE_TIMEOUT {
			workflow.GetLogger(ctx).Error(
				"Authorization failed — 2-minute SLA breached",
				"transactionID", transactionID,
			)
		}
		return "", err
	}
	return result, nil
}

// @@@SNIPEND
