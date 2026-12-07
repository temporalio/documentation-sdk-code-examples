// Package eventaccumulator holds the examples for the Event Accumulator design
// pattern page on docs.temporal.io.
package eventaccumulator

import "time"

// maxAwaitTime is the inactivity window: the Workflow processes its batch when
// no Signal arrives for this long.
const maxAwaitTime = 10 * time.Second

// OrderItem is one event. OrderID is the bucket key and ItemID the deduplication key.
type OrderItem struct {
	OrderID string `json:"orderId"`
	ItemID  string `json:"itemId"`
}
