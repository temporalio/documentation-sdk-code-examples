// Package periodicsequence holds the periodic sequence example: a Child
// Workflow that polls in a loop and continues as new.
package periodicsequence

import "context"

// DoPoll checks the service once and returns its current status.
func DoPoll(ctx context.Context) (string, error) {
	return externalService.CheckStatus()
}
