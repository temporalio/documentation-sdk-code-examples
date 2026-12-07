package batch

import (
	"context"
	"errors"
	"testing"

	"github.com/stretchr/testify/require"
	"go.temporal.io/sdk/testsuite"
)

func run(t *testing.T, details any) BatchResult {
	var processed []string
	processItem = func(ctx context.Context, itemID string) error {
		processed = append(processed, itemID)
		if itemID == "b" {
			return errors.New("item b failed")
		}
		return nil
	}
	t.Cleanup(func() { processItem = func(context.Context, string) error { return nil } })

	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestActivityEnvironment()
	env.RegisterActivity(ProcessBatch)
	if details != nil {
		env.SetHeartbeatDetails(details)
	}
	value, err := env.ExecuteActivity(ProcessBatch, []string{"a", "b", "c", "d"})
	require.NoError(t, err)
	var result BatchResult
	require.NoError(t, value.Get(&result))
	return result
}

func TestCountsProcessedAndFailedItems(t *testing.T) {
	require.Equal(t, BatchResult{ProcessedCount: 3, FailedCount: 1}, run(t, nil))
}

func TestResumesAfterTheLastProcessedID(t *testing.T) {
	// The previous attempt got through "b", with one success and one failure.
	result := run(t, ProgressState{ProcessedCount: 1, FailedCount: 1, LastProcessedID: "b"})

	require.Equal(t, BatchResult{ProcessedCount: 3, FailedCount: 1}, result)
}
