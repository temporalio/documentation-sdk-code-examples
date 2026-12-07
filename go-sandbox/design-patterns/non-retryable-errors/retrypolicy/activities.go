// Package orders, in this folder, leaves the retry decision to the Workflow's
// RetryPolicy.
package orders

import (
	"context"
	"fmt"

	"go.temporal.io/sdk/temporal"
)

// @@@SNIPSTART go-pattern-non-retryable-errors-policy-activity
func ProcessOrder(ctx context.Context, orderID string) (string, error) {
	resp, err := httpClient.Post(fmt.Sprintf("/orders/%s/process", orderID))
	if err != nil {
		return "", err
	}
	if resp.StatusCode == 404 {
		// Use NewApplicationError, not NewNonRetryableApplicationError
		return "", temporal.NewApplicationError(
			fmt.Sprintf("order %s not found", orderID), "OrderNotFoundError",
		)
	}
	if resp.StatusCode == 422 {
		return "", temporal.NewApplicationError(
			fmt.Sprintf("order %s rejected: %s", orderID, resp.ErrorDetail), "ValidationError",
		)
	}
	if resp.StatusCode >= 500 {
		return "", fmt.Errorf("orders API returned %d", resp.StatusCode)
	}
	return resp.ConfirmationID, nil
}

// @@@SNIPEND
