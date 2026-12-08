package slidingwindow

import (
	"context"

	"go.temporal.io/sdk/activity"
)

// ProcessRecord processes one record. Make it idempotent: it can run more than once.
func ProcessRecord(ctx context.Context, recordID string) error {
	activity.GetLogger(ctx).Info("Processing record", "id", recordID)
	return nil
}
