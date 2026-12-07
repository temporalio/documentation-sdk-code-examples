// Package frequent holds the frequent polling example: a loop inside one
// Activity that heartbeats on each check.
package frequent

import (
	"context"
	"time"

	"go.temporal.io/sdk/activity"
)

// @@@SNIPSTART go-pattern-polling-frequent-activity
func DoPoll(ctx context.Context) (string, error) {
	for {
		activity.RecordHeartbeat(ctx)

		result, err := externalService.CheckStatus()
		if err != nil {
			return "", err
		}

		if result == "COMPLETED" {
			return result, nil
		}

		select {
		case <-ctx.Done():
			return "", ctx.Err()
		case <-time.After(1 * time.Second):
		}
	}
}

// @@@SNIPEND
