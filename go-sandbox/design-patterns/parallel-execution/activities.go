// Package parallelexecution holds the examples for the Parallel Execution
// design pattern page on docs.temporal.io.
package parallelexecution

import (
	"context"
	"strings"

	"go.temporal.io/sdk/temporal"
)

// Process processes one item. Items that start with "invalid" fail without
// retrying, so the error-handling example has a failure to report.
func Process(ctx context.Context, item string) (string, error) {
	if strings.HasPrefix(item, "invalid") {
		return "", temporal.NewNonRetryableApplicationError("cannot process "+item, "InvalidItem", nil)
	}
	return "processed " + item, nil
}
