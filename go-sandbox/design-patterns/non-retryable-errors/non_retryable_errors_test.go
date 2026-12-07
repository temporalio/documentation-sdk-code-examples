package nonretryableerrors_test

import (
	"testing"

	"github.com/stretchr/testify/require"
	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/testsuite"

	"my-org/quickstart/design-patterns/non-retryable-errors/ordersapi"
	retrypolicy "my-org/quickstart/design-patterns/non-retryable-errors/retrypolicy"
	throwsite "my-org/quickstart/design-patterns/non-retryable-errors/throwsite"
)

func TestThrowSiteMarksPermanentErrorsNonRetryable(t *testing.T) {
	for orderID, errorType := range map[string]string{"missing": "OrderNotFoundError", "invalid": "ValidationError"} {
		var suite testsuite.WorkflowTestSuite
		env := suite.NewTestActivityEnvironment()
		env.RegisterActivity(throwsite.ProcessOrder)

		_, err := env.ExecuteActivity(throwsite.ProcessOrder, orderID)

		var appErr *temporal.ApplicationError
		require.ErrorAs(t, err, &appErr)
		require.Equal(t, errorType, appErr.Type())
		require.True(t, appErr.NonRetryable())
	}
}

func runOrder(t *testing.T, orderID string) (*testsuite.TestWorkflowEnvironment, string) {
	ordersapi.Client.Reset()
	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestWorkflowEnvironment()
	env.RegisterActivity(retrypolicy.ProcessOrder)
	env.ExecuteWorkflow(retrypolicy.OrderWorkflow, orderID)
	require.True(t, env.IsWorkflowCompleted())
	var result string
	if env.GetWorkflowError() == nil {
		require.NoError(t, env.GetWorkflowResult(&result))
	}
	return env, result
}

func TestRetryPolicyStopsOnListedTypes(t *testing.T) {
	for orderID, message := range map[string]string{
		"missing": "order not found: order missing not found",
		"invalid": "order rejected: order invalid rejected: quantity must be positive",
	} {
		env, _ := runOrder(t, orderID)

		require.ErrorContains(t, env.GetWorkflowError(), message)
		require.Len(t, ordersapi.Client.Requests(), 1, "one attempt")
	}
}

func TestRetryPolicyStillRetriesOtherErrors(t *testing.T) {
	env, result := runOrder(t, "flaky")

	require.NoError(t, env.GetWorkflowError())
	require.Equal(t, "conf-flaky", result)
	require.Len(t, ordersapi.Client.Requests(), 2)
}
