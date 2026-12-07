package transfer

import (
	"context"
	"strings"

	"github.com/google/uuid"
	"go.temporal.io/sdk/temporal"
)

// ExecuteTransfer moves money between accounts. Accounts whose number starts
// with "invalid" don't exist, which needs a human correction, not a retry.
func ExecuteTransfer(ctx context.Context, input TransferInput) (string, error) {
	if strings.HasPrefix(input.ToAccount, "invalid") {
		return "", temporal.NewNonRetryableApplicationError(
			"Account "+input.ToAccount+" not found", "AccountNotFoundError", nil)
	}
	return "tx-" + uuid.NewString(), nil
}
