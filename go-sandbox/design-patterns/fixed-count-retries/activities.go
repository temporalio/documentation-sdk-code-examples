// Package payments holds the examples for the Fixed Count of Retries design
// pattern page on docs.temporal.io.
package payments

import "context"

// ChargePaymentAPI calls a paid payment API. Each attempt costs money.
func ChargePaymentAPI(ctx context.Context, orderID string) (string, error) {
	return "Charged order " + orderID, nil
}

// SendWelcomeEmail sends an email. A second attempt would send a duplicate.
func SendWelcomeEmail(ctx context.Context, userID string) (string, error) {
	return "Welcome email sent to " + userID, nil
}
