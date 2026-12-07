package delayedcallback

// @@@SNIPSTART go-pattern-delayed-callback-outbound
import (
	"time"

	"go.temporal.io/sdk/workflow"
)

func DelayedCallbackWorkflow(ctx workflow.Context, input CallbackInput) error {
	workflow.GetLogger(ctx).Info("Sleeping before callback",
		"delay", input.DelaySeconds, "url", input.CallbackURL)

	// Durable sleep — survives worker restarts, server restarts, everything
	if err := workflow.Sleep(ctx, time.Duration(input.DelaySeconds)*time.Second); err != nil {
		return err
	}

	// Fire the outbound callback; Temporal retries on HTTP failure
	ao := workflow.WithActivityOptions(ctx, workflow.ActivityOptions{
		StartToCloseTimeout: 5 * time.Minute,
	})
	return workflow.ExecuteActivity(ao, SendWebhookCallback, input).Get(ao, nil)
}

// @@@SNIPEND
