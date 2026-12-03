package main

import (
	"context"
	"errors"
	"fmt"
	"log"
	"math/rand"

	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/temporal"

	"my-org/quickstart/design-patterns/saga"
)

func main() {
	opts, err := saga.ClientOptions()
	if err != nil {
		log.Fatalln("Unable to load client options", err)
	}
	c, err := client.Dial(opts)
	if err != nil {
		log.Fatalln("Unable to create client", err)
	}
	defer c.Close()

	accountID := fmt.Sprintf("acct-%06d", rand.Intn(1_000_000))
	req := saga.OpenAccountRequest{
		AccountID:     accountID,
		Address:       "1 Main St",
		ClientEmail:   "client@example.com",
		BankAccountID: fmt.Sprintf("bank-%06d", rand.Intn(1_000_000)),
	}

	run, err := c.ExecuteWorkflow(context.Background(), client.StartWorkflowOptions{
		ID:        "open-account-" + accountID,
		TaskQueue: saga.TaskQueue,
	}, saga.OpenAccount, req)
	if err != nil {
		log.Fatalln("Unable to start Workflow", err)
	}
	fmt.Println("Started Workflow", run.GetID())

	var result string
	if err := run.Get(context.Background(), &result); err != nil {
		// This sample fails on purpose, so report the failure instead of crashing.
		// The cause chain is WorkflowExecutionError -> ActivityError -> ApplicationError.
		var appErr *temporal.ApplicationError
		if errors.As(err, &appErr) {
			fmt.Println("Workflow failed after compensating:", appErr.Message())
			return
		}
		log.Fatalln("Workflow failed", err)
	}
	fmt.Println(result)
}
