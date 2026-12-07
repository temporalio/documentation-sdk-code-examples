package batchiterator

import (
	"context"
	"fmt"

	"go.temporal.io/sdk/activity"
)

// records stands in for a paginated data source, such as a database table or an API.
var records = func() []Record {
	rs := make([]Record, 250)
	for i := range rs {
		rs[i] = Record{ID: fmt.Sprintf("record-%d", i)}
	}
	return rs
}()

// FetchPage returns up to limit records, starting at offset.
func FetchPage(ctx context.Context, offset int, limit int) ([]Record, error) {
	if offset >= len(records) {
		return []Record{}, nil
	}
	return records[offset:min(offset+limit, len(records))], nil
}

// ProcessRecord processes one record. Make it idempotent: it can run more than once.
func ProcessRecord(ctx context.Context, record Record) error {
	activity.GetLogger(ctx).Info("Processing record", "id", record.ID)
	return nil
}
