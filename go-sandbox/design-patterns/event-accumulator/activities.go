package eventaccumulator

import (
	"context"
	"fmt"
)

// ProcessItems processes one accumulated batch.
func ProcessItems(ctx context.Context, bucketKey string, items []OrderItem) (string, error) {
	return fmt.Sprintf("Order %s: %d items fulfilled", bucketKey, len(items)), nil
}
