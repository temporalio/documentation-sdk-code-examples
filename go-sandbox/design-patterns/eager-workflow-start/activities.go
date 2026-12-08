package eagerworkflowstart

import (
	"context"
	"fmt"

	"github.com/google/uuid"
	"go.temporal.io/sdk/temporal"
)

func ValidateTransaction(ctx context.Context, req TransactionRequest) (Transaction, error) {
	if req.Amount <= 0 {
		return Transaction{}, temporal.NewNonRetryableApplicationError(
			fmt.Sprintf("invalid amount: %v", req.Amount), "InvalidAmount", nil)
	}
	return Transaction{ID: "tx-" + uuid.NewString(), Amount: req.Amount, Currency: req.Currency, Status: "VALIDATED"}, nil
}

func SettleTransaction(ctx context.Context, tx Transaction) (Transaction, error) {
	tx.Status = "SETTLED"
	return tx, nil
}
