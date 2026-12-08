package main

import (
	"testing"

	"github.com/sony/gobreaker/v2"
	"github.com/stretchr/testify/require"
	"go.temporal.io/sdk/testsuite"

	payment "my-org/quickstart/design-patterns/activity-dependency-injection"
	"my-org/quickstart/design-patterns/activity-dependency-injection/circuitbreaker"
)

const attempts = 10

// chargeWhileDown calls ChargeCustomer attempts times against a payment API
// that is down and returns the errors. breakerFor gives the breaker for each call.
func chargeWhileDown(t *testing.T, api *payment.FakePaymentAPI, breakerFor func() *gobreaker.CircuitBreaker[string]) []error {
	var ts testsuite.WorkflowTestSuite
	var errs []error
	for i := 0; i < attempts; i++ {
		env := ts.NewTestActivityEnvironment()
		a := &circuitbreaker.Activities{PaymentAPI: api, EmailClient: payment.NewInMemoryEmailClient(), Breaker: breakerFor()}
		env.RegisterActivity(a)
		_, err := env.ExecuteActivity(a.ChargeCustomer, "order-1", 100)
		require.Error(t, err)
		errs = append(errs, err)
	}
	return errs
}

// One breaker shared by every execution opens after gobreaker's default of
// more than 5 consecutive failures, then fails calls without reaching the API.
func TestSharedBreakerOpens(t *testing.T) {
	api := payment.NewFakePaymentAPI()
	api.Down = true
	breaker := newBreaker()

	errs := chargeWhileDown(t, api, func() *gobreaker.CircuitBreaker[string] { return breaker })

	require.Equal(t, 6, api.Calls())
	require.Equal(t, gobreaker.StateOpen, breaker.State())
	for _, err := range errs[:6] {
		require.ErrorContains(t, err, payment.ErrPaymentAPIUnavailable.Error())
	}
	for _, err := range errs[6:] {
		require.ErrorContains(t, err, gobreaker.ErrOpenState.Error())
	}
}

// A new breaker per execution starts with empty counters every time, so it
// never opens and every call reaches the API.
func TestBreakerPerExecutionNeverOpens(t *testing.T) {
	api := payment.NewFakePaymentAPI()
	api.Down = true

	chargeWhileDown(t, api, newBreaker)

	require.Equal(t, attempts, api.Calls())
}

func TestBreakerPassesResultThrough(t *testing.T) {
	var ts testsuite.WorkflowTestSuite
	env := ts.NewTestActivityEnvironment()
	a := &circuitbreaker.Activities{PaymentAPI: payment.NewFakePaymentAPI(), EmailClient: payment.NewInMemoryEmailClient(), Breaker: newBreaker()}
	env.RegisterActivity(a)

	val, err := env.ExecuteActivity(a.ChargeCustomer, "order-1", 100)
	require.NoError(t, err)
	var chargeID string
	require.NoError(t, val.Get(&chargeID))
	require.Equal(t, "charge-order-1", chargeID)
}
