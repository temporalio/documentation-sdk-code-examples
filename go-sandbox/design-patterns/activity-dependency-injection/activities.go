// @@@SNIPSTART go-pattern-activity-dependency-injection-activities
package activitydependencyinjection

import (
	"context"

	"go.temporal.io/sdk/activity"
)

type Activities struct {
	DBClient    DBClient
	EmailClient EmailClient
}

func (a *Activities) ChargeCustomer(ctx context.Context, orderID string, amount int) (string, error) {
	logger := activity.GetLogger(ctx)
	logger.Info("Charging customer", "orderID", orderID, "amount", amount)

	receiptID, err := a.DBClient.ProcessPayment(orderID, amount)
	if err != nil {
		return "", err
	}

	return receiptID, nil
}

func (a *Activities) SendReceipt(ctx context.Context, email string, receiptID string) error {
	return a.EmailClient.Send(email, "Payment Receipt", receiptID)
}

// @@@SNIPEND
