package pickfirst

// @@@SNIPSTART go-pattern-pick-first-workflow
import (
	"time"

	"go.temporal.io/sdk/workflow"
)

func PickFirstWorkflow(ctx workflow.Context) (string, error) {
	selector := workflow.NewSelector(ctx)
	var firstResponse string
	var firstErr error

	childCtx, cancelHandler := workflow.WithCancel(ctx)
	childCtx = workflow.WithActivityOptions(childCtx, workflow.ActivityOptions{
		StartToCloseTimeout: 2 * time.Minute,
		HeartbeatTimeout:    10 * time.Second,
	})

	f1 := workflow.ExecuteActivity(childCtx, SampleActivity, "option1")
	f2 := workflow.ExecuteActivity(childCtx, SampleActivity, "option2")

	selector.AddFuture(f1, func(f workflow.Future) {
		firstErr = f.Get(ctx, &firstResponse)
	}).AddFuture(f2, func(f workflow.Future) {
		firstErr = f.Get(ctx, &firstResponse)
	})

	selector.Select(ctx) // Blocks until first completes
	cancelHandler()      // Cancel remaining activities

	return firstResponse, firstErr
}

// @@@SNIPEND
