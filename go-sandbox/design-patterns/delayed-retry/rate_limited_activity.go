package delayedretry

import (
	"context"
	"fmt"
	"strconv"
	"time"

	"go.temporal.io/sdk/temporal"
)

// @@@SNIPSTART go-pattern-delayed-retry-rate-limited
func CallApi(ctx context.Context, endpoint string) (string, error) {
	response, err := httpClient.Get(endpoint)
	if err != nil {
		return "", err
	}

	if response.StatusCode == 429 {
		if retryAfter := response.Header.Get("Retry-After"); retryAfter != "" {
			seconds, _ := strconv.Atoi(retryAfter)
			return "", temporal.NewApplicationErrorWithOptions(
				fmt.Sprintf("Rate limited — retrying after %ds", seconds),
				"RateLimitError",
				temporal.ApplicationErrorOptions{NextRetryDelay: time.Duration(seconds) * time.Second},
			)
		}
		return "", temporal.NewApplicationError("Rate limited — retrying per RetryPolicy", "RateLimitError")
	}

	return response.Body, nil
}

// @@@SNIPEND
