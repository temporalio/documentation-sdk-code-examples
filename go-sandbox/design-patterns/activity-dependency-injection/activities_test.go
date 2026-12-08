package activitydependencyinjection

import (
	"testing"

	"github.com/stretchr/testify/require"
	"go.temporal.io/sdk/testsuite"
)

// The Activities run against in-memory dependencies, with no database or mail
// server.
func TestActivitiesUseInjectedDependencies(t *testing.T) {
	var ts testsuite.WorkflowTestSuite
	env := ts.NewTestActivityEnvironment()
	db := NewInMemoryDBClient()
	email := NewInMemoryEmailClient()
	a := &Activities{DBClient: db, EmailClient: email}
	env.RegisterActivity(a)

	val, err := env.ExecuteActivity(a.ChargeCustomer, "order-1", 4200)
	require.NoError(t, err)
	var receiptID string
	require.NoError(t, val.Get(&receiptID))
	require.Equal(t, "receipt-order-1", receiptID)
	require.Equal(t, []Payment{{OrderID: "order-1", Amount: 4200}}, db.Payments())

	_, err = env.ExecuteActivity(a.SendReceipt, "customer@example.com", receiptID)
	require.NoError(t, err)
	require.Equal(t, []Email{{To: "customer@example.com", Subject: "Payment Receipt", Body: "receipt-order-1"}}, email.Sent())
}
