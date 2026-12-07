package delayedcallback_test

import (
	"context"
	"io"
	"net/http"
	"net/http/httptest"
	"os/exec"
	"sync"
	"testing"
	"time"

	"github.com/stretchr/testify/require"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	dc "my-org/quickstart/design-patterns/delayed-callback"
)

func TestOrderProcessesThePaymentFromTheWebhook(t *testing.T) {
	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestWorkflowEnvironment()
	env.RegisterActivity(dc.ProcessPayment)
	env.RegisterDelayedCallback(func() {
		env.SignalWorkflow(dc.SignalName, dc.PaymentPayload{PaymentID: "pay-1", Amount: 99.99})
	}, time.Minute)

	env.ExecuteWorkflow(dc.OrderWorkflow, dc.OrderInput{OrderID: "o-1", Amount: 99.99})

	require.NoError(t, env.GetWorkflowError())
	var result string
	require.NoError(t, env.GetWorkflowResult(&result))
	require.Equal(t, "Payment pay-1 processed for 99.99", result)
}

func TestOrderTimesOutWithoutAPayment(t *testing.T) {
	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestWorkflowEnvironment()
	env.RegisterActivity(dc.ProcessPayment)

	env.ExecuteWorkflow(dc.OrderWorkflow, dc.OrderInput{OrderID: "o-1", Amount: 99.99})

	var result string
	require.NoError(t, env.GetWorkflowResult(&result))
	require.Equal(t, "Order o-1: timed out waiting for payment", result)
}

func TestOutboundCallbackFiresAfterTheDelay(t *testing.T) {
	var mu sync.Mutex
	var received []string
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		mu.Lock()
		received = append(received, string(body))
		mu.Unlock()
	}))
	defer server.Close()

	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestWorkflowEnvironment()
	env.RegisterActivity(dc.SendWebhookCallback)
	start := env.Now()

	env.ExecuteWorkflow(dc.DelayedCallbackWorkflow, dc.CallbackInput{CallbackURL: server.URL, Data: "order shipped", DelaySeconds: 3600})

	require.NoError(t, env.GetWorkflowError())
	require.Equal(t, []string{`{"data":"order shipped"}`}, received)
	require.GreaterOrEqual(t, env.Now().Sub(start), time.Hour)
}

// Completing an Activity from outside needs a real client, so this test runs on a dev server.
func TestCallbackCompletesTheActivityWithItsResult(t *testing.T) {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	require.NoError(t, err)
	t.Cleanup(func() { _ = server.Stop() })
	c := server.Client()

	w := worker.New(c, dc.TaskQueue, worker.Options{})
	w.RegisterWorkflow(dc.JobWorkflow)
	w.RegisterActivity(dc.SubmitJob)
	require.NoError(t, w.Start())
	t.Cleanup(w.Stop)

	ctx := context.Background()
	run, err := c.ExecuteWorkflow(ctx, client.StartWorkflowOptions{TaskQueue: dc.TaskQueue}, dc.JobWorkflow, dc.JobInput{Payload: "train model"})
	require.NoError(t, err)
	require.Eventually(t, func() bool { return len(dc.PendingJobs()) == 1 }, 10*time.Second, 50*time.Millisecond)

	require.NoError(t, dc.CompleteJob(ctx, c, dc.PendingJobs()[0], "model trained"))

	var result string
	require.NoError(t, run.Get(ctx, &result))
	require.Equal(t, "model trained", result)
}
