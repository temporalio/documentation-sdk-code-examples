package main

import (
	"context"
	"os/exec"
	"strings"
	"testing"

	"github.com/stretchr/testify/require"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	dc "my-org/quickstart/design-patterns/delayed-callback"
)

func TestSendWebhookStartsTheOrderAndDeliversThePayment(t *testing.T) {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	require.NoError(t, err)
	t.Cleanup(func() { _ = server.Stop() })
	c := server.Client()

	w := worker.New(c, dc.TaskQueue, worker.Options{})
	w.RegisterWorkflow(dc.OrderWorkflow)
	w.RegisterActivity(dc.ProcessPayment)
	require.NoError(t, w.Start())
	t.Cleanup(w.Stop)

	result, err := sendWebhook(context.Background(), c)

	require.NoError(t, err)
	require.True(t, strings.HasPrefix(result, "Payment pay-"), result)
	require.True(t, strings.HasSuffix(result, "processed for 99.99"), result)
}
