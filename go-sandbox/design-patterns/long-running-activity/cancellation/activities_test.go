package cancellation

import (
	"context"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	"github.com/stretchr/testify/require"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/converter"
	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"
	"go.temporal.io/sdk/workflow"
)

func writeFile(t *testing.T, n int) string {
	lines := make([]string, n)
	for i := range lines {
		lines[i] = fmt.Sprintf("line-%d", i)
	}
	path := filepath.Join(t.TempDir(), "data.txt")
	require.NoError(t, os.WriteFile(path, []byte(strings.Join(lines, "\n")+"\n"), 0o600))
	return path
}

// processFile runs the Activity from a Workflow so the test can cancel it.
func processFile(ctx workflow.Context, path string) error {
	ctx = workflow.WithActivityOptions(ctx, workflow.ActivityOptions{
		StartToCloseTimeout: time.Minute,
		HeartbeatTimeout:    2 * time.Second,
		WaitForCancellation: true,
	})
	return workflow.ExecuteActivity(ctx, ProcessLargeFile, path).Get(ctx, nil)
}

// The in-memory test environment resolves a cancelled Activity without waiting
// for it, so this test runs on a dev server where cancellation arrives through
// a heartbeat.
func TestCancellationRunsCleanup(t *testing.T) {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	require.NoError(t, err)
	t.Cleanup(func() { _ = server.Stop() })
	c := server.Client()

	w := worker.New(c, "long-running-activity", worker.Options{})
	w.RegisterWorkflow(processFile)
	w.RegisterActivity(ProcessLargeFile)
	require.NoError(t, w.Start())
	t.Cleanup(w.Stop)

	var processed atomic.Int32
	started := make(chan struct{})
	processLine = func(line string) {
		if processed.Add(1) == 5 {
			close(started)
		}
		time.Sleep(10 * time.Millisecond)
	}
	var cleanedUp atomic.Bool
	cleanupResources = func() { cleanedUp.Store(true) }
	t.Cleanup(func() { processLine = func(string) {}; cleanupResources = func() {} })

	run, err := c.ExecuteWorkflow(context.Background(), client.StartWorkflowOptions{TaskQueue: "long-running-activity"}, processFile, writeFile(t, 1000))
	require.NoError(t, err)
	<-started
	require.NoError(t, c.CancelWorkflow(context.Background(), run.GetID(), ""))

	var canceled *temporal.CanceledError
	require.ErrorAs(t, run.Get(context.Background(), nil), &canceled)
	require.True(t, cleanedUp.Load(), "cleanupResources ran before the Activity returned")
	require.Less(t, int(processed.Load()), 1000)
}

func TestResumesFromTheLastHeartbeat(t *testing.T) {
	var processed []string
	processLine = func(line string) { processed = append(processed, line) }
	t.Cleanup(func() { processLine = func(string) {} })

	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestActivityEnvironment()
	env.RegisterActivity(ProcessLargeFile)
	env.SetHeartbeatDetails(5)
	var heartbeats []int
	env.SetOnActivityHeartbeatListener(func(_ *activity.Info, d converter.EncodedValues) {
		var line int
		require.NoError(t, d.Get(&line))
		heartbeats = append(heartbeats, line)
	})
	_, err := env.ExecuteActivity(ProcessLargeFile, writeFile(t, 10))
	require.NoError(t, err)

	require.Equal(t, []string{"line-5", "line-6", "line-7", "line-8", "line-9"}, processed)
	// Heartbeats are throttled, so only the first one is guaranteed to be recorded.
	// It records line 5, the line about to be processed.
	require.Equal(t, 5, heartbeats[0])
}
