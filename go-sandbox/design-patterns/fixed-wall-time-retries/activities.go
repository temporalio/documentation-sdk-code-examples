// Package paymentauth holds the examples for the Fixed Wall-Time Retries design
// pattern page on docs.temporal.io.
package paymentauth

import "context"

// AuthorizeTransaction asks the payment processor to authorize the transaction.
func AuthorizeTransaction(ctx context.Context, transactionID string) (string, error) {
	return "Authorized " + transactionID, nil
}
