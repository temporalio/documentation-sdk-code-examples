package saga

import (
	"context"
	"fmt"

	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/temporal"
)

// Forward steps. Each one would call a separate service in a real application.

func CreateAccount(ctx context.Context, req OpenAccountRequest) error {
	activity.GetLogger(ctx).Info(fmt.Sprintf("Created account %s", req.AccountID))
	return nil
}

func AddAddress(ctx context.Context, req OpenAccountRequest) error {
	activity.GetLogger(ctx).Info(fmt.Sprintf("Added address %q to account %s", req.Address, req.AccountID))
	return nil
}

func AddClient(ctx context.Context, req OpenAccountRequest) error {
	activity.GetLogger(ctx).Info(fmt.Sprintf("Added client %s to account %s", req.ClientEmail, req.AccountID))
	return nil
}

func AddBankAccount(ctx context.Context, req OpenAccountRequest) error {
	// Fail on purpose so the Workflow runs its compensations.
	// Non-retryable, so the failure reaches the Workflow without retry delays.
	return temporal.NewNonRetryableApplicationError(
		fmt.Sprintf("Bank rejected account %s", req.BankAccountID),
		"BankAccountRejected",
		nil,
	)
}

// Compensations. Each one is idempotent and safe to run when its forward step
// never ran, because the Workflow registers it before running that step.

func ClearPostalAddresses(ctx context.Context, req OpenAccountRequest) error {
	activity.GetLogger(ctx).Info(fmt.Sprintf("Compensation: cleared postal addresses for account %s", req.AccountID))
	return nil
}

func RemoveClient(ctx context.Context, req OpenAccountRequest) error {
	activity.GetLogger(ctx).Info(fmt.Sprintf("Compensation: removed client %s from account %s", req.ClientEmail, req.AccountID))
	return nil
}

func DisconnectBankAccounts(ctx context.Context, req OpenAccountRequest) error {
	activity.GetLogger(ctx).Info(fmt.Sprintf("Compensation: disconnected bank accounts from account %s", req.AccountID))
	return nil
}
