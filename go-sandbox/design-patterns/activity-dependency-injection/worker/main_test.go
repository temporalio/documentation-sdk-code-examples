package main

import (
	"context"
	"fmt"
	"os/exec"
	"sort"
	"testing"

	"github.com/stretchr/testify/require"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"

	payment "my-org/quickstart/design-patterns/activity-dependency-injection"
)

// Every Workflow on the Worker uses the one set of dependencies injected at
// startup.
func TestWorkerSharesInjectedDependencies(t *testing.T) {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	// Use the installed Temporal CLI when there is one, instead of downloading it.
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	require.NoError(t, err)
	defer server.Stop()

	c, err := client.Dial(client.Options{HostPort: server.FrontendHostPort()})
	require.NoError(t, err)
	defer c.Close()

	db := payment.NewInMemoryDBClient()
	email := payment.NewInMemoryEmailClient()
	w := newWorker(c, &payment.Activities{DBClient: db, EmailClient: email})
	require.NoError(t, w.Start())
	defer w.Stop()

	ctx := context.Background()
	var runs []client.WorkflowRun
	for i := 1; i <= 3; i++ {
		run, err := c.ExecuteWorkflow(ctx, client.StartWorkflowOptions{
			ID:        fmt.Sprintf("payment-order-%d", i),
			TaskQueue: "payment",
		}, payment.PaymentWorkflow, fmt.Sprintf("order-%d", i), i*100, fmt.Sprintf("customer%d@example.com", i))
		require.NoError(t, err)
		runs = append(runs, run)
	}
	for _, run := range runs {
		require.NoError(t, run.Get(ctx, nil))
	}

	payments := db.Payments()
	sort.Slice(payments, func(i, j int) bool { return payments[i].OrderID < payments[j].OrderID })
	require.Equal(t, []payment.Payment{
		{OrderID: "order-1", Amount: 100},
		{OrderID: "order-2", Amount: 200},
		{OrderID: "order-3", Amount: 300},
	}, payments)

	sent := email.Sent()
	sort.Slice(sent, func(i, j int) bool { return sent[i].To < sent[j].To })
	require.Equal(t, []payment.Email{
		{To: "customer1@example.com", Subject: "Payment Receipt", Body: "receipt-order-1"},
		{To: "customer2@example.com", Subject: "Payment Receipt", Body: "receipt-order-2"},
		{To: "customer3@example.com", Subject: "Payment Receipt", Body: "receipt-order-3"},
	}, sent)
}
