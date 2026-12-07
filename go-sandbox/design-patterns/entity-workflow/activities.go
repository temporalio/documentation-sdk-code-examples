package entityworkflow

import (
	"context"
	"strings"

	"go.temporal.io/sdk/temporal"
)

// ValidateProfile rejects a profile whose email address has no "@".
func ValidateProfile(ctx context.Context, data ProfileData) error {
	if !strings.Contains(data.Email, "@") {
		return temporal.NewNonRetryableApplicationError("invalid email address: "+data.Email, "InvalidProfile", nil)
	}
	return nil
}
