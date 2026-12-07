// @@@SNIPSTART go-pattern-delayed-callback-starter
package main

import (
	"context"
	"fmt"
	"log"
	"time"

	"go.temporal.io/sdk/client"

	dc "my-org/quickstart/design-patterns/delayed-callback"
)

func main() {
	c, err := client.Dial(client.Options{HostPort: "localhost:7233"})
	if err != nil {
		log.Fatalln("Unable to create client:", err)
	}
	defer c.Close()

	result, err := sendWebhook(context.Background(), c)
	if err != nil {
		log.Fatalln(err)
	}
	fmt.Printf("Order completed: %s\n", result)
}

func sendWebhook(ctx context.Context, c client.Client) (string, error) {
	orderID := fmt.Sprintf("order-%d", time.Now().UnixMilli())
	workflowID := "order-" + orderID

	order := dc.OrderInput{OrderID: orderID, Amount: 99.99}
	payment := dc.PaymentPayload{
		PaymentID: fmt.Sprintf("pay-%d", time.Now().UnixMilli()),
		Amount:    99.99,
	}

	fmt.Printf("Sending webhook for order %s\n", orderID)

	// Signal-with-Start: atomically starts the workflow (if not running) and
	// delivers the payment signal — this is exactly what your HTTP handler would do.
	we, err := c.SignalWithStartWorkflow(
		ctx,
		workflowID,
		dc.SignalName,
		payment,
		client.StartWorkflowOptions{
			TaskQueue: dc.TaskQueue,
		},
		dc.OrderWorkflow,
		order,
	)
	if err != nil {
		return "", fmt.Errorf("SignalWithStart failed: %w", err)
	}
	fmt.Printf("Webhook signal sent: %s\n", payment.PaymentID)

	var result string
	if err := we.Get(ctx, &result); err != nil {
		return "", fmt.Errorf("Workflow result failed: %w", err)
	}
	return result, nil
}

// @@@SNIPEND
