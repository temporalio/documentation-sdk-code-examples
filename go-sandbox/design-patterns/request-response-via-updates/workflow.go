// Package requestresponse holds the examples for the Request-Response via
// Updates design pattern page on docs.temporal.io.
package requestresponse

// @@@SNIPSTART go-pattern-request-response-via-updates-workflow
import (
	"fmt"

	"github.com/google/uuid"
	"go.temporal.io/sdk/workflow"
)

const MaxTasks = 10

type AssignmentResult struct {
	AssignmentID string
	TaskName     string
	TotalTasks   int
}

func TaskWorkflow(ctx workflow.Context) error {
	tasks := []string{}

	err := workflow.SetUpdateHandlerWithOptions(
		ctx,
		"AssignTask",
		func(ctx workflow.Context, taskName string) (AssignmentResult, error) {
			// SideEffect records the random ID in history, so replays reuse it
			var assignmentID string
			err := workflow.SideEffect(ctx, func(ctx workflow.Context) interface{} {
				return uuid.NewString()
			}).Get(&assignmentID)
			if err != nil {
				return AssignmentResult{}, err
			}
			tasks = append(tasks, taskName)
			return AssignmentResult{
				AssignmentID: assignmentID,
				TaskName:     taskName,
				TotalTasks:   len(tasks),
			}, nil
		},
		workflow.UpdateHandlerOptions{
			Validator: func(taskName string) error {
				if len(tasks) >= MaxTasks {
					return fmt.Errorf("task limit reached")
				}
				return nil
			},
		},
	)
	if err != nil {
		return err
	}

	err = workflow.SetQueryHandler(ctx, "GetTasks", func() ([]string, error) {
		return tasks, nil
	})
	if err != nil {
		return err
	}

	return workflow.Await(ctx, func() bool { return false })
}

// @@@SNIPEND
