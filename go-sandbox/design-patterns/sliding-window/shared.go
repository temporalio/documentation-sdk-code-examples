// Package slidingwindow holds the examples for the Sliding Window design
// pattern page on docs.temporal.io.
package slidingwindow

const (
	TaskQueue        = "sliding-window"
	CompletionSignal = "recordCompleted"
	// WindowSize is the number of concurrent child Workflows. Each in-flight
	// child counts toward the parent's 2,000 pending-actions limit.
	WindowSize = 50
)

type SlidingWindowInput struct {
	RecordIDs  []string
	WindowSize int
	// StartIndex is the next record to start a child for.
	StartIndex int
	// TotalProcessed is the records completed across all runs.
	TotalProcessed int
	// Active is the children started by earlier runs that haven't signaled yet.
	Active int
}
