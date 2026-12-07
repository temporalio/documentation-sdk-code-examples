package approval

// @@@SNIPSTART go-pattern-approval-workflow
import (
	"fmt"
	"time"

	"go.temporal.io/sdk/workflow"
)

func ApprovalWorkflow(ctx workflow.Context, requestId string, timeout time.Duration) (string, error) {
	var approvalData *ApprovalData
	status := "PENDING"

	// Query handler: expose current status without mutating state
	err := workflow.SetQueryHandler(ctx, "getStatus", func() (string, error) {
		return status, nil
	})
	if err != nil {
		return "", err
	}

	// Receive the approval signal in a goroutine
	workflow.Go(ctx, func(ctx workflow.Context) {
		signalChan := workflow.GetSignalChannel(ctx, "submitApproval")
		signalChan.Receive(ctx, &approvalData)
	})

	// Block until the signal sets approvalData, or time out (ok=false)
	approved, err := workflow.AwaitWithTimeout(ctx, timeout, func() bool {
		return approvalData != nil
	})
	if err != nil {
		return "", err
	}

	if approved {
		status = approvalData.Decision
		return fmt.Sprintf("Request %s %s by %s", requestId, status, approvalData.Approver), nil
	}
	status = "TIMEOUT"
	return fmt.Sprintf("Request %s timed out", requestId), nil
}

// @@@SNIPEND
