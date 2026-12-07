// Package pickfirst holds the examples for the Pick First design pattern page
// on docs.temporal.io.
package pickfirst

// @@@SNIPSTART go-pattern-pick-first-activity
import (
	"context"
	"fmt"
	"time"

	"go.temporal.io/sdk/activity"
)

func SampleActivity(ctx context.Context, branchID string) (string, error) {
	logger := activity.GetLogger(ctx)

	for elapsed := 0; elapsed < 60; elapsed++ {
		time.Sleep(time.Second)

		activity.RecordHeartbeat(ctx, "status-report")

		select {
		case <-ctx.Done():
			logger.Info(fmt.Sprintf("Branch %s cancelled", branchID))
			return "", ctx.Err()
		default:
			// Continue working
		}
	}

	return fmt.Sprintf("Branch %s completed", branchID), nil
}

// @@@SNIPEND
