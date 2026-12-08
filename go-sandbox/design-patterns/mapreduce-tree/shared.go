// Package mapreducetree holds the examples for the MapReduce Tree design
// pattern page on docs.temporal.io.
package mapreducetree

const (
	TaskQueue    = "mapreduce-tree"
	ResultSignal = "nodeResult"
	// LeafThreshold is the record count at or below which a Node starts one Leaf per record.
	LeafThreshold = 5
	// MaxDepth fails the tree if it grows deeper than this.
	MaxDepth = 10
)

// ResultPayload carries results up the tree.
type ResultPayload struct {
	ID      string
	Results []string
}
