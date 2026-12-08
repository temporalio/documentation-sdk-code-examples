package mapreducetree

import "context"

// ProcessLeaf processes one record and returns its result.
func ProcessLeaf(ctx context.Context, record string) (string, error) {
	return "processed-" + record, nil
}
