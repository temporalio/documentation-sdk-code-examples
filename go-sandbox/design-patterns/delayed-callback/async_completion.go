package delayedcallback

// @@@SNIPSTART go-pattern-delayed-callback-async-completion
import (
	"context"
	"encoding/hex"
	"fmt"

	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/client"
)

// SubmitJob submits a job and returns immediately; the activity completes
// when the external callback arrives and calls CompleteAsyncActivity.
func SubmitJob(ctx context.Context, input JobInput) (string, error) {
	info := activity.GetInfo(ctx)

	// Persist the task token so the callback handler can retrieve it by job ID
	taskToken := info.TaskToken
	jobID := fmt.Sprintf("job-%d", info.StartedTime.UnixMilli())

	if err := persistTaskToken(jobID, hex.EncodeToString(taskToken)); err != nil {
		return "", err
	}

	fmt.Printf("Job %s submitted; waiting for async callback\n", jobID)

	// Return ErrResultPending to tell Temporal not to mark the activity complete yet
	return "", activity.ErrResultPending
}

// CompleteJob is called by your webhook callback handler to unblock the workflow.
func CompleteJob(ctx context.Context, c client.Client, jobID string, result string) error {
	tokenHex, err := loadTaskToken(jobID)
	if err != nil {
		return err
	}
	taskToken, err := hex.DecodeString(tokenHex)
	if err != nil {
		return err
	}
	return c.CompleteActivity(ctx, taskToken, result, nil)
}

// @@@SNIPEND
