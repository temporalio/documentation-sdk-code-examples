package delayedstart

import (
	"context"
	"time"

	"go.temporal.io/sdk/client"
)

// @@@SNIPSTART go-pattern-delayed-start-client
func StartDelayedWorkflow(c client.Client) (client.WorkflowRun, error) {
	workflowOptions := client.StartWorkflowOptions{
		ID:         WorkflowID,
		TaskQueue:  TaskQueue,
		StartDelay: 30 * time.Second,
	}

	we, err := c.ExecuteWorkflow(context.Background(), workflowOptions, DelayedStartWorkflow)
	// Created now, executes in 30 seconds
	return we, err
}

// @@@SNIPEND

// @@@SNIPSTART go-pattern-delayed-start-notification-client
func ScheduleNotification(c client.Client) (client.WorkflowRun, error) {
	workflowOptions := client.StartWorkflowOptions{
		TaskQueue:  TaskQueue,
		StartDelay: 1 * time.Hour,
	}

	we, err := c.ExecuteWorkflow(
		context.Background(), workflowOptions, NotificationWorkflow, "Your trial expires soon",
	)
	return we, err
}

// @@@SNIPEND
