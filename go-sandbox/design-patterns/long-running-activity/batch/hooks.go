// Package batch holds the example that heartbeats a progress state with
// several fields.
package batch

import "context"

// processItem handles one item. Tests replace it to make some items fail.
var processItem = func(ctx context.Context, itemID string) error { return nil }
