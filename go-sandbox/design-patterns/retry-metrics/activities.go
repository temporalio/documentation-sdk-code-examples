// @@@SNIPSTART go-pattern-retry-metrics-activity
package downstream

import (
	"context"

	"go.temporal.io/sdk/activity"
)

const alertThreshold = 5

func CallDownstreamService(ctx context.Context, endpoint string) (string, error) {
	info := activity.GetInfo(ctx)

	if info.Attempt > alertThreshold {
		activity.GetMetricsHandler(ctx).
			Counter("high_activity_error_count").
			Inc(1)
	}

	// Attempt the actual work — returns an error on failure, triggering a retry
	response, err := downstream.Call(endpoint)
	if err != nil {
		return "", err
	}
	return response.Data, nil
}

// @@@SNIPEND
