// @@@SNIPSTART go-pattern-eager-workflow-start-starter
// starter.go — starts the Worker in the same process, then executes the Workflow eagerly
package main

import (
	"context"
	"fmt"
	"log"

	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/worker"

	. "my-org/quickstart/design-patterns/eager-workflow-start"
)

func main() {
	c, err := client.Dial(client.Options{})
	if err != nil {
		log.Fatalln("Unable to create Temporal client:", err)
	}
	defer c.Close()

	result, err := runTransaction(c)
	if err != nil {
		log.Fatalln("Workflow failed:", err)
	}
	fmt.Printf("Transaction complete: ID=%s Status=%s\n", result.ID, result.Status)
}

func runTransaction(c client.Client) (Transaction, error) {
	// Start the Worker non-blocking — it must share this process and client.
	w := worker.New(c, TaskQueue, worker.Options{})
	w.RegisterWorkflow(TransactionWorkflow)
	w.RegisterActivity(ValidateTransaction)
	w.RegisterActivity(SettleTransaction)
	if err := w.Start(); err != nil {
		return Transaction{}, fmt.Errorf("unable to start worker: %w", err)
	}
	defer w.Stop()

	run, err := c.ExecuteWorkflow(context.Background(), client.StartWorkflowOptions{
		ID:               "eager-workflow-start-demo",
		TaskQueue:        TaskQueue,
		EnableEagerStart: true, // Dispatch first WorkflowTask inline
	}, TransactionWorkflow, TransactionRequest{Amount: 100.00, Currency: "USD"})
	if err != nil {
		return Transaction{}, fmt.Errorf("failed to start workflow: %w", err)
	}

	var result Transaction
	err = run.Get(context.Background(), &result)
	return result, err
}

// @@@SNIPEND
