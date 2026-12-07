package paymentauth_test

import (
	"context"
	"errors"
	"os/exec"
	"sync/atomic"
	"testing"

	"github.com/stretchr/testify/require"
	enumspb "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	paymentauth "my-org/quickstart/design-patterns/fixed-wall-time-retries"
)

// processor fails a set number of times and counts attempts.
type processor struct {
	failures int32
	attempts atomic.Int32
}

func (p *processor) authorize(ctx context.Context, transactionID string) (string, error) {
	if p.attempts.Add(1) <= p.failures {
		return "", errors.New("processor unavailable")
	}
	return "Authorized " + transactionID, nil
}

func TestRetriesUntilSuccessWithinTheBudget(t *testing.T) {
	p := &processor{failures: 2}
	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestWorkflowEnvironment()
	env.RegisterActivityWithOptions(p.authorize, activity.RegisterOptions{Name: "AuthorizeTransaction"})

	env.ExecuteWorkflow(paymentauth.PaymentAuthWorkflow, "tx-1")

	require.NoError(t, env.GetWorkflowError())
	var result string
	require.NoError(t, env.GetWorkflowResult(&result))
	require.Equal(t, "Authorized tx-1", result)
	require.Equal(t, int32(3), p.attempts.Load())
}

// The in-memory test environment doesn't set retry states, so this test runs
// on a dev server. It uses the 30-second Workflow so it takes 30 seconds, not 2 minutes.
func TestStopsRetryingWhenTheBudgetRunsOut(t *testing.T) {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	require.NoError(t, err)
	t.Cleanup(func() { _ = server.Stop() })
	c := server.Client()

	p := &processor{failures: 1000}
	w := worker.New(c, "fixed-wall-time-retries", worker.Options{})
	w.RegisterWorkflow(paymentauth.ShortSLAPaymentAuthWorkflow)
	w.RegisterActivityWithOptions(p.authorize, activity.RegisterOptions{Name: "AuthorizeTransaction"})
	require.NoError(t, w.Start())
	t.Cleanup(w.Stop)

	run, err := c.ExecuteWorkflow(context.Background(), client.StartWorkflowOptions{TaskQueue: "fixed-wall-time-retries"}, paymentauth.ShortSLAPaymentAuthWorkflow, "tx-2")
	require.NoError(t, err)

	// The server stops when the next retry can't start before the deadline, so the
	// cause is the last attempt's error and the retry state records the timeout.
	var actErr *temporal.ActivityError
	require.ErrorAs(t, run.Get(context.Background(), nil), &actErr)
	require.Equal(t, enumspb.RETRY_STATE_TIMEOUT, actErr.RetryState())
	var appErr *temporal.ApplicationError
	require.ErrorAs(t, actErr, &appErr)
	require.Greater(t, p.attempts.Load(), int32(2))
}
