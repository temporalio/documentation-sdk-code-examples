package delayedstart

import "go.temporal.io/sdk/workflow"

// @@@SNIPSTART go-pattern-delayed-start-notification-workflow
func NotificationWorkflow(ctx workflow.Context, message string) error {
	logger := workflow.GetLogger(ctx)
	logger.Info("Sending notification: " + message)
	return nil
}

// @@@SNIPEND
