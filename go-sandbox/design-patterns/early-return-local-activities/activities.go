package earlyreturnlocal

import (
	"context"
	"fmt"
	"time"

	"github.com/google/uuid"
	"go.temporal.io/sdk/temporal"
)

// CompletionTime is how long the settlement step takes, so callers can see the early return.
const CompletionTime = 2 * time.Second

func ValidateTransaction(ctx context.Context, req TransactionRequest) (Transaction, error) {
	if req.Amount <= 0 {
		return Transaction{}, temporal.NewNonRetryableApplicationError(
			fmt.Sprintf("invalid amount: %v", req.Amount), "InvalidAmount", nil)
	}
	return Transaction{ID: "tx-" + uuid.NewString(), Amount: req.Amount, Currency: req.Currency, Status: "VALIDATED"}, nil
}

// InitTransaction opens the transaction in the ledger for its currency.
func InitTransaction(ctx context.Context, tx Transaction) (Transaction, error) {
	if tx.Currency != "USD" && tx.Currency != "EUR" {
		return Transaction{}, temporal.NewNonRetryableApplicationError(
			"no ledger for currency "+tx.Currency, "UnsupportedCurrency", nil)
	}
	tx.Status = "INITIALIZED"
	return tx, nil
}

// CompleteTransaction settles the transaction with slow external systems.
func CompleteTransaction(ctx context.Context, tx Transaction) error {
	time.Sleep(CompletionTime)
	return nil
}

// CancelTransaction releases anything Phase 1 set up for the transaction.
func CancelTransaction(ctx context.Context, tx Transaction) error {
	return nil
}
