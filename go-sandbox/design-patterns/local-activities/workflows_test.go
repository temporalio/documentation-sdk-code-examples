package localactivities_test

import (
	"context"
	"os/exec"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/stretchr/testify/require"
	enumspb "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	localactivities "my-org/quickstart/design-patterns/local-activities"
)

// Runs against a dev server so the test can read the Workflow's Event History.
func TestRunsAllThreeActivitiesInOneWorkflowTask(t *testing.T) {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	// Use the installed Temporal CLI when there is one, instead of downloading it.
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	require.NoError(t, err)
	defer func() { require.NoError(t, server.Stop()) }()
	c := server.Client()

	w := worker.New(c, localactivities.TaskQueue, worker.Options{})
	w.RegisterWorkflow(localactivities.TransactionWorkflow)
	w.RegisterActivity(localactivities.ValidateTransaction)
	w.RegisterActivity(localactivities.ReserveFunds)
	w.RegisterActivity(localactivities.SettleTransaction)
	require.NoError(t, w.Start())
	defer w.Stop()

	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	run, err := c.ExecuteWorkflow(ctx, client.StartWorkflowOptions{
		ID:        "local-activities-go-" + uuid.NewString(),
		TaskQueue: localactivities.TaskQueue,
	}, localactivities.TransactionWorkflow, localactivities.TransactionRequest{ID: "tx-1", Amount: 100})
	require.NoError(t, err)
	var tx localactivities.Transaction
	require.NoError(t, run.Get(ctx, &tx))
	require.Equal(t, localactivities.Transaction{ID: "tx-1", Amount: 100, Status: "settled"}, tx)

	counts := map[enumspb.EventType]int{}
	iter := c.GetWorkflowHistory(ctx, run.GetID(), run.GetRunID(), false, enumspb.HISTORY_EVENT_FILTER_TYPE_ALL_EVENT)
	for iter.HasNext() {
		event, err := iter.Next()
		require.NoError(t, err)
		counts[event.EventType]++
	}
	// Each Local Activity is recorded as a marker, not as Activity Task events.
	require.Equal(t, 3, counts[enumspb.EVENT_TYPE_MARKER_RECORDED])
	require.Equal(t, 0, counts[enumspb.EVENT_TYPE_ACTIVITY_TASK_SCHEDULED])
	// All three ran inside a single Workflow Task.
	require.Equal(t, 1, counts[enumspb.EVENT_TYPE_WORKFLOW_TASK_COMPLETED])
}
