package approval

// @@@SNIPSTART go-pattern-approval-multi-level-workflow
import (
	"fmt"
	"time"

	"go.temporal.io/sdk/workflow"
)

func MultiLevelApprovalWorkflow(ctx workflow.Context, requestId string, timeoutPerLevel time.Duration) (string, error) {
	var approvals []MultiLevelApprovalData
	requiredLevels := []string{"L1", "L2", "L3"}

	// Collect every approval Signal as it arrives
	workflow.Go(ctx, func(ctx workflow.Context) {
		signalChan := workflow.GetSignalChannel(ctx, "submitApproval")
		for {
			var data MultiLevelApprovalData
			signalChan.Receive(ctx, &data)
			approvals = append(approvals, data)
		}
	})

	// Require approval at each level in sequence
	for _, level := range requiredLevels {
		lv := level
		// Wait for a Signal carrying this level's approval
		ok, err := workflow.AwaitWithTimeout(ctx, timeoutPerLevel, func() bool {
			for _, a := range approvals {
				if a.Level == lv {
					return true
				}
			}
			return false
		})
		if err != nil {
			return "", err
		}
		if !ok {
			return fmt.Sprintf("Timeout at %s", lv), nil
		}

		var approval MultiLevelApprovalData
		for _, a := range approvals {
			if a.Level == lv {
				approval = a
				break
			}
		}
		// Stop the chain early if any level rejects
		if approval.Decision == "REJECTED" {
			return fmt.Sprintf("Rejected at %s by %s", lv, approval.Approver), nil
		}
	}

	return "Fully approved through all levels", nil
}

// @@@SNIPEND
