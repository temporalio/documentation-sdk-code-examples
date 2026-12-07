package continueasnew

import (
	"context"
	"fmt"
)

// TotalRecords is the size of the sample data source.
const TotalRecords = 250

// recordID returns the ID of the nth record. IDs sort in record order.
func recordID(n int) string { return fmt.Sprintf("record-%04d", n) }

// FetchBatch returns up to size records that come after cursor. An empty
// cursor starts from the beginning.
func FetchBatch(ctx context.Context, cursor string, size int) ([]Record, error) {
	var batch []Record
	for n := 1; n <= TotalRecords && len(batch) < size; n++ {
		if id := recordID(n); id > cursor {
			batch = append(batch, Record{ID: id})
		}
	}
	return batch, nil
}

// Process handles one record.
func Process(ctx context.Context, record Record) error {
	return nil
}
