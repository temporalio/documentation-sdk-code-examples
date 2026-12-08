// @@@SNIPSTART go-pattern-activity-dependency-injection-worker
package main

import (
	"log"

	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/worker"

	payment "my-org/quickstart/design-patterns/activity-dependency-injection"
)

func main() {
	c, err := client.Dial(client.Options{})
	if err != nil {
		log.Fatalln("Unable to create client", err)
	}
	defer c.Close()

	// Inject dependencies at Worker startup
	w := newWorker(c, &payment.Activities{
		DBClient:    payment.NewInMemoryDBClient(),
		EmailClient: payment.NewInMemoryEmailClient(),
	})

	err = w.Run(worker.InterruptCh())
	if err != nil {
		log.Fatalln("Unable to start worker", err)
	}
}

func newWorker(c client.Client, activities *payment.Activities) worker.Worker {
	w := worker.New(c, "payment", worker.Options{})
	w.RegisterWorkflow(payment.PaymentWorkflow)
	w.RegisterActivity(activities)
	return w
}

// @@@SNIPEND
