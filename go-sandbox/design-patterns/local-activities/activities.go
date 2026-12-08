package localactivities

import (
	"context"

	"go.temporal.io/sdk/temporal"
)

func ValidateTransaction(ctx context.Context, req TransactionRequest) (Transaction, error) {
	if req.Amount <= 0 {
		return Transaction{}, temporal.NewNonRetryableApplicationError("amount must be positive", "InvalidAmount", nil)
	}
	return Transaction{ID: req.ID, Amount: req.Amount, Status: "validated"}, nil
}

func ReserveFunds(ctx context.Context, tx Transaction) (Transaction, error) {
	tx.Status = "reserved"
	return tx, nil
}

func SettleTransaction(ctx context.Context, tx Transaction) (Transaction, error) {
	tx.Status = "settled"
	return tx, nil
}
