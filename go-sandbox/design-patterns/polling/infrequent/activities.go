// Package infrequent holds the infrequent polling example: one check per
// Activity attempt, with a fixed retry interval between attempts.
package infrequent

import (
	"context"
	"fmt"
)

// @@@SNIPSTART go-pattern-polling-infrequent-activity
func DoPoll(ctx context.Context) (string, error) {
	result, err := externalService.CheckStatus()
	if err != nil {
		return "", err
	}

	if result != "COMPLETED" {
		return "", fmt.Errorf("service not ready, will retry")
	}

	return result, nil
}

// @@@SNIPEND
