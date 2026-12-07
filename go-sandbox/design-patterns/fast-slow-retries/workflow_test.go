package downstream_test

import (
	"context"
	"errors"
	"testing"

	"github.com/stretchr/testify/require"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/testsuite"

	downstream "my-org/quickstart/design-patterns/fast-slow-retries"
)

// run executes the Workflow against a downstream stand-in that fails a set number
// of times, and returns the result and each call's attempt number.
func run(t *testing.T, failures int) (string, []int32) {
	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestWorkflowEnvironment()
	calls := 0
	var attempts []int32
	env.RegisterActivityWithOptions(func(ctx context.Context, request string) (string, error) {
		calls++
		attempts = append(attempts, activity.GetInfo(ctx).Attempt)
		if calls <= failures {
			return "", errors.New("downstream unavailable")
		}
		return "Handled " + request, nil
	}, activity.RegisterOptions{Name: "CallDownstream"})

	env.ExecuteWorkflow(downstream.FastSlowRetryWorkflow, "req-1")

	require.NoError(t, env.GetWorkflowError())
	var result string
	require.NoError(t, env.GetWorkflowResult(&result))
	return result, attempts
}

func TestTransientErrorsRecoverInTheFastPhase(t *testing.T) {
	result, attempts := run(t, 3)

	require.Equal(t, "Handled req-1", result)
	require.Equal(t, []int32{1, 2, 3, 4}, attempts)
}

func TestExhaustedFastPhaseSwitchesToSlowRetries(t *testing.T) {
	result, attempts := run(t, 12)

	require.Equal(t, "Handled req-1", result)
	// Ten fast attempts, then a new Activity whose third attempt succeeds.
	require.Equal(t, []int32{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 1, 2, 3}, attempts)
}
