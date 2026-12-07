// Package delayedstart holds the examples for the Delayed Start design pattern
// page on docs.temporal.io.
package delayedstart

import "go.temporal.io/sdk/workflow"

const (
	// WorkflowID is the ID the first example starts its Workflow with.
	WorkflowID = "delayed-start"
	// TaskQueue is the Task Queue the examples' Workers poll.
	TaskQueue = "delayed-start"
)

// DelayedStartWorkflow is the Workflow the first example starts with a delay.
func DelayedStartWorkflow(ctx workflow.Context) (string, error) {
	return "started", nil
}
