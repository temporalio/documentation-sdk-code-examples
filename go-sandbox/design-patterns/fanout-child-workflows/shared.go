// Package fanout holds the examples for the Fan-Out Child Workflows design
// pattern page on docs.temporal.io.
package fanout

import "context"

const (
	TaskQueue = "fanout-child-workflows"
	// ChunkSize is the records per child Workflow. Stay well under the 2,000
	// in-flight Activity limit.
	ChunkSize = 500
)

// ProcessRecord processes one record, fetched by its position in the record set.
func ProcessRecord(ctx context.Context, index int) error {
	return nil
}
