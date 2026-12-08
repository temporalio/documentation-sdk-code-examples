package workerspecifictaskqueue

// @@@SNIPSTART go-pattern-worker-specific-taskqueue-workflow
import (
	"time"

	"go.temporal.io/sdk/workflow"
)

const maxAttempts = 5

func FileProcessingWorkflow(ctx workflow.Context, source string, destination string) error {
	// Retry the whole sequence, so a failed host is replaced by whichever
	// Worker picks up the next download.
	var err error
	for attempt := 1; attempt <= maxAttempts; attempt++ {
		if err = processFile(ctx, source, destination); err == nil {
			return nil
		}
		workflow.GetLogger(ctx).Warn("Attempt failed, retrying on another host", "attempt", attempt, "error", err)
	}
	return err
}

func processFile(ctx workflow.Context, source string, destination string) error {
	defaultOptions := workflow.ActivityOptions{
		StartToCloseTimeout: 20 * time.Second,
	}
	defaultCtx := workflow.WithActivityOptions(ctx, defaultOptions)

	// @@@SNIPSTART go-pattern-worker-specific-taskqueue-switch
	var activities *StoreActivities
	var downloaded TaskQueueFileNamePair
	err := workflow.ExecuteActivity(defaultCtx, activities.Download, source).Get(ctx, &downloaded)
	if err != nil {
		return err
	}

	hostOptions := workflow.ActivityOptions{
		TaskQueue:              downloaded.HostTaskQueue,
		ScheduleToStartTimeout: 10 * time.Second,
		StartToCloseTimeout:    20 * time.Second,
	}
	hostCtx := workflow.WithActivityOptions(ctx, hostOptions)

	var processed string
	err = workflow.ExecuteActivity(hostCtx, activities.Process, downloaded.FileName).Get(ctx, &processed)
	if err != nil {
		return err
	}

	return workflow.ExecuteActivity(hostCtx, activities.Upload, processed, destination).Get(ctx, nil)
	// @@@SNIPEND go-pattern-worker-specific-taskqueue-switch
}

// @@@SNIPEND go-pattern-worker-specific-taskqueue-workflow
