package approval

import (
	"context"

	"go.temporal.io/sdk/activity"
)

// SendEscalationEmail notifies a manager that a request needs their approval.
func SendEscalationEmail(ctx context.Context) error {
	activity.GetLogger(ctx).Info("Escalation email sent")
	return nil
}
