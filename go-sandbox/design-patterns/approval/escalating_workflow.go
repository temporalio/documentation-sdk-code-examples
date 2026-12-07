package approval

// @@@SNIPSTART go-pattern-approval-escalation
import (
	"fmt"
	"time"

	"go.temporal.io/sdk/workflow"
)

func EscalatingApprovalWorkflow(ctx workflow.Context, requestId string, initialTimeout time.Duration) (string, error) {
	var approvalData *ApprovalData
	escalated := false

	workflow.Go(ctx, func(ctx workflow.Context) {
		signalChan := workflow.GetSignalChannel(ctx, "submitApproval")
		signalChan.Receive(ctx, &approvalData)
	})

	// Wait for the first approval within the initial timeout
	ok, err := workflow.AwaitWithTimeout(ctx, initialTimeout, func() bool {
		return approvalData != nil
	})
	if err != nil {
		return "", err
	}

	if !ok {
		// No response in time: escalate to a manager, then wait longer
		escalated = true

		ao := workflow.ActivityOptions{
			StartToCloseTimeout: 10 * time.Second,
		}
		actCtx := workflow.WithActivityOptions(ctx, ao)
		// Notify the manager via an Activity
		err = workflow.ExecuteActivity(actCtx, SendEscalationEmail).Get(ctx, nil)
		if err != nil {
			return "", err
		}

		// Extended wait for the escalated approval
		ok, err = workflow.AwaitWithTimeout(ctx, 24*time.Hour, func() bool {
			return approvalData != nil
		})
		if err != nil {
			return "", err
		}
		if !ok {
			return "Escalation timeout - auto-rejected", nil
		}
	}

	escalationNote := ""
	if escalated {
		escalationNote = " (escalated)"
	}

	return fmt.Sprintf("%s by %s%s", approvalData.Decision, approvalData.Approver, escalationNote), nil
}

// @@@SNIPEND
