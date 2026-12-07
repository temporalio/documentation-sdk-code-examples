// Package continueasnew holds the examples for the Continue-As-New design
// pattern page on docs.temporal.io.
package continueasnew

// BatchSize is the most records one FetchBatch call returns.
const BatchSize = 100

// Record is one item from the data source.
type Record struct {
	ID string `json:"id"`
}
