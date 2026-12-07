// @@@SNIPSTART go-pattern-non-retryable-errors-throw-site
package orders

import (
	"context"
	"fmt"

	"go.temporal.io/sdk/temporal"
)

func ProcessOrder(ctx context.Context, orderID string) (string, error) {
	resp, err := httpClient.Post(fmt.Sprintf("/orders/%s/process", orderID))
	if err != nil {
		return "", err
	}
	if resp.StatusCode == 404 {
		return "", temporal.NewNonRetryableApplicationError(
			fmt.Sprintf("order %s not found", orderID),
			"OrderNotFoundError",
			nil,
		)
	}
	if resp.StatusCode == 422 {
		return "", temporal.NewNonRetryableApplicationError(
			fmt.Sprintf("order %s rejected: %s", orderID, resp.ErrorDetail),
			"ValidationError",
			nil,
		)
	}
	if resp.StatusCode >= 500 {
		return "", fmt.Errorf("orders API returned %d", resp.StatusCode)
	}
	return resp.ConfirmationID, nil
}

// @@@SNIPEND
