// @@@SNIPSTART go-pattern-activity-dependency-injection-breaker-activities
package circuitbreaker

import (
	"context"

	"github.com/sony/gobreaker/v2"
	"go.temporal.io/sdk/activity"

	payment "my-org/quickstart/design-patterns/activity-dependency-injection"
)

type Activities struct {
	PaymentAPI  payment.PaymentAPI
	EmailClient payment.EmailClient
	Breaker     *gobreaker.CircuitBreaker[string]
}

func (a *Activities) ChargeCustomer(ctx context.Context, orderID string, amount int) (string, error) {
	logger := activity.GetLogger(ctx)
	logger.Info("Charging customer", "orderID", orderID, "amount", amount)

	// The breaker rejects the call immediately when it is open,
	// returning gobreaker.ErrOpenState without touching the API.
	return a.Breaker.Execute(func() (string, error) {
		return a.PaymentAPI.Charge(orderID, amount)
	})
}

func (a *Activities) SendReceipt(ctx context.Context, email string, receiptID string) error {
	return a.EmailClient.Send(email, "Payment Receipt", receiptID)
}

// @@@SNIPEND
