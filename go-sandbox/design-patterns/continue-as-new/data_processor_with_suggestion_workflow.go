package continueasnew

import (
	"time"

	"go.temporal.io/sdk/workflow"
)

// @@@SNIPSTART go-pattern-continue-as-new-suggested
func DataProcessorWithSuggestionWorkflow(ctx workflow.Context, cursor string, totalProcessed int) (int, error) {
	ao := workflow.ActivityOptions{StartToCloseTimeout: time.Minute}
	ctx = workflow.WithActivityOptions(ctx, ao)

	for {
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

			// Check if history is getting large
			if workflow.GetInfo(ctx).GetContinueAsNewSuggested() {
				return 0, workflow.NewContinueAsNewError(ctx, DataProcessorWithSuggestionWorkflow, cursor, totalProcessed)
			}
		}

		if len(batch) < BatchSize {
			// No more data to process
			return totalProcessed, nil
		}
	}
}

// @@@SNIPEND
