package delayedretry

import (
	"context"
	"fmt"
	"time"

	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/temporal"
)

// @@@SNIPSTART go-pattern-delayed-retry-attempt-proportional
func Process(ctx context.Context, input string) (string, error) {
	attempt := activity.GetInfo(ctx).Attempt

	result, err := downstreamService.Call(input)
	if err != nil {
		// Custom delay: 3 seconds × attempt number (3s, 6s, 9s, …)
		return "", temporal.NewApplicationErrorWithOptions(
			fmt.Sprintf("Service unavailable on attempt %d", attempt),
			"ServiceUnavailable",
			temporal.ApplicationErrorOptions{
				Cause:          err,
				NextRetryDelay: 3 * time.Second * time.Duration(attempt),
			},
		)
	}
	return result, nil
}

// @@@SNIPEND
