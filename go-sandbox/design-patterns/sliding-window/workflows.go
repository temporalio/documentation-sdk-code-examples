package slidingwindow

// @@@SNIPSTART go-pattern-sliding-window-workflow
import (
	"errors"
	"fmt"
	"time"

	enums "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/workflow"
)

// RecordProcessorWorkflow is the child Workflow: it processes one record and
// signals the parent on completion.
func RecordProcessorWorkflow(ctx workflow.Context, recordID string) error {
	ao := workflow.ActivityOptions{StartToCloseTimeout: 30 * time.Second}
	ctx = workflow.WithActivityOptions(ctx, ao)

	if err := workflow.ExecuteActivity(ctx, ProcessRecord, recordID).Get(ctx, nil); err != nil {
		return err
	}

	// Read the parent's Workflow ID from context. It is stable across the parent's
	// ContinueAsNew runs, so signaling by Workflow ID (empty run ID) always reaches
	// the current run. Ignore the not-found error: the parent may have already closed.
	parentID := workflow.GetInfo(ctx).ParentWorkflowExecution.ID
	err := workflow.SignalExternalWorkflow(ctx, parentID, "", CompletionSignal, recordID).Get(ctx, nil)
	var notFound *temporal.UnknownExternalWorkflowExecutionError
	if errors.As(err, &notFound) {
		return nil
	}
	return err
}

// SlidingWindowWorkflow is the parent Workflow: it maintains a fixed window of
// concurrent Child Workflows and calls ContinueAsNew after dispatching windowSize
// children so history stays bounded.
func SlidingWindowWorkflow(ctx workflow.Context, input SlidingWindowInput) (int, error) {
	windowSize := input.WindowSize
	if windowSize <= 0 {
		windowSize = WindowSize
	}
	recordIDs := input.RecordIDs
	parentID := workflow.GetInfo(ctx).WorkflowExecution.ID
	completedCh := workflow.GetSignalChannel(ctx, CompletionSignal)

	nextIndex := input.StartIndex
	// Total records completed across all runs, carried over via ContinueAsNew.
	totalProcessed := input.TotalProcessed
	// Children started in this run; triggers ContinueAsNew once it hits windowSize.
	dispatched := 0
	// Live in-flight count: +1 per start, -1 per completion signal, carried across runs.
	active := input.Active

	startChild := func(recordID string) error {
		cwo := workflow.ChildWorkflowOptions{
			WorkflowID:        fmt.Sprintf("%s/record-%s", parentID, recordID),
			TaskQueue:         TaskQueue,
			ParentClosePolicy: enums.PARENT_CLOSE_POLICY_ABANDON,
		}
		future := workflow.ExecuteChildWorkflow(workflow.WithChildOptions(ctx, cwo), RecordProcessorWorkflow, recordID)
		// Wait for the child to start so the command commits before any ContinueAsNew.
		return future.GetChildWorkflowExecution().Get(ctx, nil)
	}

	// countCompleted counts the completion Signals already delivered, without blocking.
	// A Signal left unread in the channel is lost when the run continues as new.
	countCompleted := func() {
		for completedCh.ReceiveAsync(nil) {
			totalProcessed++
			active--
		}
	}

	// Slide the window: keep it full, starting one child per free slot.
	for nextIndex < len(recordIDs) {
		countCompleted()
		// Backpressure: if the window is full, block on the completion channel until an
		// in-flight child signals, freeing a slot. Otherwise start without waiting.
		if active >= windowSize {
			completedCh.Receive(ctx, nil)
			totalProcessed++
			active--
		}
		if err := startChild(recordIDs[nextIndex]); err != nil {
			return 0, err
		}
		nextIndex++
		dispatched++
		active++

		// Once this run has filled the window with fresh children, ContinueAsNew so
		// history stays bounded. Carry active so the next run knows how many children
		// will still signal it.
		if dispatched >= windowSize {
			countCompleted()
			return 0, workflow.NewContinueAsNewError(ctx, SlidingWindowWorkflow, SlidingWindowInput{
				RecordIDs:      recordIDs,
				WindowSize:     windowSize,
				StartIndex:     nextIndex,
				TotalProcessed: totalProcessed,
				Active:         active,
			})
		}
	}

	// Drain all remaining in-flight children.
	for active > 0 {
		completedCh.Receive(ctx, nil)
		totalProcessed++
		active--
	}
	return totalProcessed, nil
}

// @@@SNIPEND
