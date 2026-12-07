package downstream

import (
	"context"

	"go.temporal.io/sdk/activity"
)

// CallDownstreamServiceWithTags is CallDownstreamService, with tags on the metric.
func CallDownstreamServiceWithTags(ctx context.Context, endpoint string) (string, error) {
	info := activity.GetInfo(ctx)

	// @@@SNIPSTART go-pattern-retry-metrics-tags
	if info.Attempt > alertThreshold {
		activity.GetMetricsHandler(ctx).
			WithTags(map[string]string{
				"activity_type": info.ActivityType.Name,
				"endpoint":      endpoint,
			}).
			Counter("high_activity_error_count").
			Inc(1)
	}
	// @@@SNIPEND

	response, err := downstream.Call(endpoint)
	if err != nil {
		return "", err
	}
	return response.Data, nil
}
