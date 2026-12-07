// Package earlyreturn holds the examples for the Early Return design pattern
// page on docs.temporal.io.
package earlyreturn

import (
	"context"
	"fmt"
	"time"

	"github.com/google/uuid"
	"go.temporal.io/sdk/temporal"
)

const (
	TaskQueue  = "transactions"
	UpdateName = "returnInitResult"
)

// CompletionTime is how long the completion step takes, so callers can see the early return.
var CompletionTime = 2 * time.Second

type TransactionRequest struct {
	Amount   float64
	Currency string
}

type Transaction struct {
	ID     string
	Status string
}

// Init validates the request and reserves a transaction ID. The Workflow runs
// it as a Local Activity.
func (r TransactionRequest) Init(ctx context.Context) (*Transaction, error) {
	if r.Amount <= 0 {
		return nil, temporal.NewNonRetryableApplicationError(fmt.Sprintf("invalid amount: %v", r.Amount), "InvalidAmount", nil)
	}
	return &Transaction{ID: "tx-" + uuid.NewString(), Status: "INITIALIZED"}, nil
}

func CompleteTransaction(ctx context.Context, tx *Transaction) error {
	time.Sleep(CompletionTime)
	return nil
}

func CancelTransaction(ctx context.Context, tx *Transaction) error {
	return nil
}
