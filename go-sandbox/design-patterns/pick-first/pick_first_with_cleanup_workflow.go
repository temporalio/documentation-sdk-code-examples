package pickfirst

// @@@SNIPSTART go-pattern-pick-first-with-cleanup
import (
	"time"

	"go.temporal.io/sdk/workflow"
)

func PickFirstWithCleanup(ctx workflow.Context) (string, error) {
	selector := workflow.NewSelector(ctx)
	var firstResponse string
	var firstErr error

	childCtx, cancelHandler := workflow.WithCancel(ctx)
	childCtx = workflow.WithActivityOptions(childCtx, workflow.ActivityOptions{
		StartToCloseTimeout: 2 * time.Minute,
		HeartbeatTimeout:    10 * time.Second,
		WaitForCancellation: true,
	})

	f1 := workflow.ExecuteActivity(childCtx, SampleActivity, "branch1")
	f2 := workflow.ExecuteActivity(childCtx, SampleActivity, "branch2")
	pendingFutures := []workflow.Future{f1, f2}

	selector.AddFuture(f1, func(f workflow.Future) {
		firstErr = f.Get(ctx, &firstResponse)
	}).AddFuture(f2, func(f workflow.Future) {
		firstErr = f.Get(ctx, &firstResponse)
	})

	selector.Select(ctx)
	cancelHandler()

	// Wait for all activities to finish cancellation
	for _, f := range pendingFutures {
		_ = f.Get(ctx, nil)
	}

	return firstResponse, firstErr
}

// @@@SNIPEND
