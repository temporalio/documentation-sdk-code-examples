package main

import (
	"context"
	"os/exec"
	"strings"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/stretchr/testify/require"
	enumspb "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	. "my-org/quickstart/design-patterns/eager-workflow-start"
)

func startDevServer(t *testing.T) *testsuite.DevServer {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	// Use the installed Temporal CLI when there is one, instead of downloading it.
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	require.NoError(t, err)
	t.Cleanup(func() { require.NoError(t, server.Stop()) })
	return server
}

func startedEagerly(t *testing.T, c client.Client, workflowID string) bool {
	iter := c.GetWorkflowHistory(context.Background(), workflowID, "", false, enumspb.HISTORY_EVENT_FILTER_TYPE_ALL_EVENT)
	event, err := iter.Next()
	require.NoError(t, err)
	return event.GetWorkflowExecutionStartedEventAttributes().GetEagerExecutionAccepted()
}

func TestStarterRunsTheFirstWorkflowTaskEagerly(t *testing.T) {
	server := startDevServer(t)
	result, err := runTransaction(server.Client())
	require.NoError(t, err)
	require.True(t, strings.HasPrefix(result.ID, "tx-"))
	require.Equal(t, "SETTLED", result.Status)

	// The server handed the first Workflow Task to the starter's own Worker.
	require.True(t, startedEagerly(t, server.Client(), "eager-workflow-start-demo"))
}

func TestAWorkerOnAnotherClientGetsNoEagerTask(t *testing.T) {
	server := startDevServer(t)
	w := worker.New(server.Client(), TaskQueue, worker.Options{})
	w.RegisterWorkflow(TransactionWorkflow)
	w.RegisterActivity(ValidateTransaction)
	w.RegisterActivity(SettleTransaction)
	require.NoError(t, w.Start())
	defer w.Stop()

	// The Worker and the starter use separate clients, as in separate processes.
	starter, err := client.Dial(client.Options{HostPort: server.FrontendHostPort()})
	require.NoError(t, err)
	defer starter.Close()

	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	workflowID := "eager-go-" + uuid.NewString()
	run, err := starter.ExecuteWorkflow(ctx, client.StartWorkflowOptions{
		ID:               workflowID,
		TaskQueue:        TaskQueue,
		EnableEagerStart: true,
	}, TransactionWorkflow, TransactionRequest{Amount: 100.00, Currency: "USD"})
	require.NoError(t, err)

	// The start falls back to normal dispatch and still completes.
	var result Transaction
	require.NoError(t, run.Get(ctx, &result))
	require.Equal(t, "SETTLED", result.Status)
	require.False(t, startedEagerly(t, starter, workflowID))
}
