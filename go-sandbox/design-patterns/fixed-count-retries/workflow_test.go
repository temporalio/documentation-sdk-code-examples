package payments_test

import (
	"context"
	"errors"
	"os/exec"
	"testing"

	"github.com/stretchr/testify/require"
	enumspb "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	payments "my-org/quickstart/design-patterns/fixed-count-retries"
)

// api fails a set number of times and counts attempts.
type api struct {
	failures int
	attempts int
}

func (a *api) call(result string) (string, error) {
	a.attempts++
	if a.attempts <= a.failures {
		return "", errors.New("API unavailable")
	}
	return result, nil
}

func newEnv(a *api) *testsuite.TestWorkflowEnvironment {
	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestWorkflowEnvironment()
	env.RegisterActivityWithOptions(func(ctx context.Context, orderID string) (string, error) {
		return a.call("Charged order " + orderID)
	}, activity.RegisterOptions{Name: "ChargePaymentAPI"})
	env.RegisterActivityWithOptions(func(ctx context.Context, userID string) (string, error) {
		return a.call("Welcome email sent to " + userID)
	}, activity.RegisterOptions{Name: "SendWelcomeEmail"})
	return env
}

func TestPaymentSucceedsWithinTheCap(t *testing.T) {
	a := &api{failures: 2}
	env := newEnv(a)
	env.ExecuteWorkflow(payments.PaymentWorkflow, "order-1")

	require.NoError(t, env.GetWorkflowError())
	var result string
	require.NoError(t, env.GetWorkflowResult(&result))
	require.Equal(t, "Charged order order-1", result)
	require.Equal(t, 3, a.attempts)
}

// The in-memory test environment doesn't set the retry state on the Activity
// error, so this test runs on a dev server.
func TestPaymentStopsAfterThreeAttempts(t *testing.T) {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	require.NoError(t, err)
	t.Cleanup(func() { _ = server.Stop() })
	c := server.Client()

	a := &api{failures: 100}
	w := worker.New(c, "fixed-count-retries", worker.Options{})
	w.RegisterWorkflow(payments.PaymentWorkflow)
	w.RegisterActivityWithOptions(func(ctx context.Context, orderID string) (string, error) {
		return a.call("Charged order " + orderID)
	}, activity.RegisterOptions{Name: "ChargePaymentAPI"})
	require.NoError(t, w.Start())
	t.Cleanup(w.Stop)

	run, err := c.ExecuteWorkflow(context.Background(), client.StartWorkflowOptions{TaskQueue: "fixed-count-retries"}, payments.PaymentWorkflow, "order-2")
	require.NoError(t, err)

	var actErr *temporal.ActivityError
	require.ErrorAs(t, run.Get(context.Background(), nil), &actErr)
	require.Equal(t, enumspb.RETRY_STATE_MAXIMUM_ATTEMPTS_REACHED, actErr.RetryState())
	require.Equal(t, 3, a.attempts)
}

func TestWelcomeEmailIsNotRetried(t *testing.T) {
	a := &api{failures: 1}
	env := newEnv(a)
	env.ExecuteWorkflow(payments.WelcomeWorkflow, "user-1")

	require.Error(t, env.GetWorkflowError())
	require.Equal(t, 1, a.attempts)
}
