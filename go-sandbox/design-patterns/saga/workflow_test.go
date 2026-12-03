package saga_test

import (
	"context"
	"errors"
	"testing"
	"time"

	"github.com/stretchr/testify/mock"
	"github.com/stretchr/testify/require"
	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/testsuite"

	"my-org/quickstart/design-patterns/saga"
)

var req = saga.OpenAccountRequest{
	AccountID:     "acct-1",
	Address:       "1 Main St",
	ClientEmail:   "client@example.com",
	BankAccountID: "bank-1",
}

type activityFunc = func(context.Context, saga.OpenAccountRequest) error

// newEnv registers every Activity with a stand-in that records its name.
// Steps and compensations named in failOn fail. The step named in hold stays
// open for an hour of test time before it completes.
func newEnv(calls *[]string, hold string, failOn ...string) *testsuite.TestWorkflowEnvironment {
	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestWorkflowEnvironment()
	steps := map[string]activityFunc{
		"CreateAccount":          saga.CreateAccount,
		"AddAddress":             saga.AddAddress,
		"AddClient":              saga.AddClient,
		"AddBankAccount":         saga.AddBankAccount,
		"ClearPostalAddresses":   saga.ClearPostalAddresses,
		"RemoveClient":           saga.RemoveClient,
		"DisconnectBankAccounts": saga.DisconnectBankAccounts,
	}
	for name, fn := range steps {
		name := name
		env.RegisterActivity(fn)
		expectation := env.OnActivity(fn, mock.Anything, mock.Anything)
		if name == hold {
			expectation = expectation.After(time.Hour)
		}
		expectation.Return(
			func(context.Context, saga.OpenAccountRequest) error {
				*calls = append(*calls, name)
				for _, f := range failOn {
					if f == name {
						return temporal.NewNonRetryableApplicationError(name+" failed", "StepFailed", nil)
					}
				}
				return nil
			}).Maybe()
	}
	return env
}

func TestCompletesWhenEveryStepSucceeds(t *testing.T) {
	var calls []string
	env := newEnv(&calls, "")
	env.ExecuteWorkflow(saga.OpenAccount, req)

	require.NoError(t, env.GetWorkflowError())
	var result string
	require.NoError(t, env.GetWorkflowResult(&result))
	require.Equal(t, "Account acct-1 opened", result)
	require.Equal(t, []string{"CreateAccount", "AddAddress", "AddClient", "AddBankAccount"}, calls)
}

func TestCompensatesInReverseOrderAndReturnsTheOriginalError(t *testing.T) {
	var calls []string
	env := newEnv(&calls, "", "AddBankAccount")
	env.ExecuteWorkflow(saga.OpenAccount, req)

	var appErr *temporal.ApplicationError
	require.True(t, errors.As(env.GetWorkflowError(), &appErr))
	require.Equal(t, "AddBankAccount failed", appErr.Message())
	require.Equal(t, []string{
		"CreateAccount", "AddAddress", "AddClient", "AddBankAccount",
		"DisconnectBankAccounts", "RemoveClient", "ClearPostalAddresses",
	}, calls)
}

func TestRunsOnlyCompensationsRegisteredBeforeTheFailure(t *testing.T) {
	var calls []string
	env := newEnv(&calls, "", "AddClient")
	env.ExecuteWorkflow(saga.OpenAccount, req)

	require.Error(t, env.GetWorkflowError())
	require.Equal(t, []string{
		"CreateAccount", "AddAddress", "AddClient",
		"RemoveClient", "ClearPostalAddresses",
	}, calls)
}

func TestKeepsCompensatingWhenACompensationFails(t *testing.T) {
	var calls []string
	env := newEnv(&calls, "", "AddBankAccount", "RemoveClient")
	env.ExecuteWorkflow(saga.OpenAccount, req)

	var appErr *temporal.ApplicationError
	require.True(t, errors.As(env.GetWorkflowError(), &appErr))
	require.Equal(t, "AddBankAccount failed", appErr.Message())
	require.Equal(t, []string{
		"CreateAccount", "AddAddress", "AddClient", "AddBankAccount",
		"DisconnectBankAccounts", "RemoveClient", "ClearPostalAddresses",
	}, calls)
}

func TestCompensatesWhenTheWorkflowIsCanceled(t *testing.T) {
	var calls []string
	// Hold the last step open long enough to cancel the Workflow during it.
	env := newEnv(&calls, "AddBankAccount")
	env.RegisterDelayedCallback(env.CancelWorkflow, time.Minute)
	env.ExecuteWorkflow(saga.OpenAccount, req)

	var canceledErr *temporal.CanceledError
	require.True(t, errors.As(env.GetWorkflowError(), &canceledErr))
	require.Equal(t, []string{
		"CreateAccount", "AddAddress", "AddClient",
		"DisconnectBankAccounts", "RemoveClient", "ClearPostalAddresses",
	}, calls)
}
