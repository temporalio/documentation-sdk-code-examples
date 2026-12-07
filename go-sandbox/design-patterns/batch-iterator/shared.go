// Package batchiterator holds the examples for the Batch Iterator design
// pattern page on docs.temporal.io.
package batchiterator

const (
	TaskQueue = "batch-iterator"
	// PageSize is the records per Workflow run. Each record adds history
	// events, so the page size bounds the history of every run.
	PageSize = 100
)

// Record is one item in the record set.
type Record struct {
	ID string
}
