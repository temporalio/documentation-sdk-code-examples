package continueasnew

import (
	"time"

	"go.temporal.io/sdk/workflow"
)

// @@@SNIPSTART go-pattern-continue-as-new-batch
func DataProcessorWorkflow(ctx workflow.Context, cursor string, totalProcessed int) (int, error) {
	ao := workflow.ActivityOptions{StartToCloseTimeout: time.Minute}
	ctx = workflow.WithActivityOptions(ctx, ao)

	var batch []Record
	err := workflow.ExecuteActivity(ctx, FetchBatch, cursor, BatchSize).Get(ctx, &batch)
	if err != nil {
		return 0, err
	}

	for _, record := range batch {
		err = workflow.ExecuteActivity(ctx, Process, record).Get(ctx, nil)
		if err != nil {
			return 0, err
		}
		totalProcessed++
		cursor = record.ID
	}

	if len(batch) == BatchSize {
		// More data to process - continue as new with updated state
		return 0, workflow.NewContinueAsNewError(ctx, DataProcessorWorkflow, cursor, totalProcessed)
	}
	// Otherwise complete normally
	return totalProcessed, nil
}

// @@@SNIPEND
