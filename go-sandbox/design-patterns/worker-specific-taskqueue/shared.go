// Package workerspecifictaskqueue holds the examples for the Worker-Specific
// Task Queues design pattern page on docs.temporal.io.
package workerspecifictaskqueue

const DefaultTaskQueue = "FileProcessing"

// @@@SNIPSTART go-pattern-worker-specific-taskqueue-result
type TaskQueueFileNamePair struct {
	HostTaskQueue string
	FileName      string
}

type StoreActivities struct {
	HostSpecificTaskQueue string
	// LocalDir stands in for this host's local disk.
	LocalDir string
}

// @@@SNIPEND
