// @@@SNIPSTART go-pattern-activity-dependency-injection-breaker-worker
package main

import (
	"log"
	"time"

	"github.com/sony/gobreaker/v2"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/worker"

	payment "my-org/quickstart/design-patterns/activity-dependency-injection"
	"my-org/quickstart/design-patterns/activity-dependency-injection/circuitbreaker"
)

func main() {
	c, err := client.Dial(client.Options{})
	if err != nil {
		log.Fatalln("Unable to create client", err)
	}
	defer c.Close()

	w := worker.New(c, "payment", worker.Options{})

	w.RegisterWorkflow(payment.PaymentWorkflow)

	// Construct the breaker once at Worker startup so its failure
	// counters are shared across all Activity executions.
	w.RegisterActivity(&circuitbreaker.Activities{
		PaymentAPI:  payment.NewFakePaymentAPI(),
		EmailClient: payment.NewInMemoryEmailClient(),
		Breaker:     newBreaker(),
	})

	err = w.Run(worker.InterruptCh())
	if err != nil {
		log.Fatalln("Unable to start worker", err)
	}
}

func newBreaker() *gobreaker.CircuitBreaker[string] {
	return gobreaker.NewCircuitBreaker[string](gobreaker.Settings{
		Name:        "payment-api",
		MaxRequests: 3,                // probes allowed while half-open
		Interval:    60 * time.Second, // window for counting failures
		Timeout:     30 * time.Second, // cool-down before half-open
	})
}

// @@@SNIPEND
