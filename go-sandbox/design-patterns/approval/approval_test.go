package approval_test

import (
	"context"
	"testing"
	"time"

	"github.com/stretchr/testify/require"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/converter"
	"go.temporal.io/sdk/testsuite"

	"my-org/quickstart/design-patterns/approval"
)

func newEnv() *testsuite.TestWorkflowEnvironment {
	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestWorkflowEnvironment()
	env.RegisterActivity(approval.SendEscalationEmail)
	return env
}

func signalAt(env *testsuite.TestWorkflowEnvironment, after time.Duration, data any) {
	env.RegisterDelayedCallback(func() { env.SignalWorkflow("submitApproval", data) }, after)
}

func result(t *testing.T, env *testsuite.TestWorkflowEnvironment) string {
	require.True(t, env.IsWorkflowCompleted())
	require.NoError(t, env.GetWorkflowError())
	var r string
	require.NoError(t, env.GetWorkflowResult(&r))
	return r
}

func status(t *testing.T, env *testsuite.TestWorkflowEnvironment) string {
	value, err := env.QueryWorkflow("getStatus")
	require.NoError(t, err)
	var s string
	require.NoError(t, value.Get(&s))
	return s
}

func TestApprovalBeforeTheTimeout(t *testing.T) {
	env := newEnv()
	signalAt(env, 10*time.Minute, approval.ApprovalData{Approver: "alice", Decision: "APPROVED"})
	env.ExecuteWorkflow(approval.ApprovalWorkflow, "req-1", time.Hour)

	require.Equal(t, "Request req-1 APPROVED by alice", result(t, env))
	require.Equal(t, "APPROVED", status(t, env))
}

func TestTimeoutWithoutAnApproval(t *testing.T) {
	env := newEnv()
	env.ExecuteWorkflow(approval.ApprovalWorkflow, "req-2", time.Hour)

	require.Equal(t, "Request req-2 timed out", result(t, env))
	require.Equal(t, "TIMEOUT", status(t, env))
}

func level(l, decision, approver string) approval.MultiLevelApprovalData {
	return approval.MultiLevelApprovalData{Level: l, Decision: decision, Approver: approver}
}

func TestMultiLevelApprovesThroughEveryLevel(t *testing.T) {
	env := newEnv()
	for i, l := range []string{"L1", "L2", "L3"} {
		signalAt(env, time.Duration(i+1)*time.Minute, level(l, "APPROVED", "alice"))
	}
	env.ExecuteWorkflow(approval.MultiLevelApprovalWorkflow, "req-3", time.Hour)

	require.Equal(t, "Fully approved through all levels", result(t, env))
}

func TestMultiLevelStopsAtARejection(t *testing.T) {
	env := newEnv()
	signalAt(env, time.Minute, level("L1", "APPROVED", "alice"))
	signalAt(env, 2*time.Minute, level("L2", "REJECTED", "bob"))
	env.ExecuteWorkflow(approval.MultiLevelApprovalWorkflow, "req-4", time.Hour)

	require.Equal(t, "Rejected at L2 by bob", result(t, env))
}

func TestMultiLevelTimesOutAtTheMissingLevel(t *testing.T) {
	env := newEnv()
	signalAt(env, time.Minute, level("L1", "APPROVED", "alice"))
	signalAt(env, 2*time.Minute, level("L2", "APPROVED", "alice"))
	env.ExecuteWorkflow(approval.MultiLevelApprovalWorkflow, "req-5", time.Hour)

	require.Equal(t, "Timeout at L3", result(t, env))
}

// countEscalations counts SendEscalationEmail calls.
func countEscalations(env *testsuite.TestWorkflowEnvironment) *int {
	count := 0
	env.SetOnActivityStartedListener(func(info *activity.Info, _ context.Context, _ converter.EncodedValues) {
		if info.ActivityType.Name == "SendEscalationEmail" {
			count++
		}
	})
	return &count
}

func TestApprovalInTimeIsNotEscalated(t *testing.T) {
	env := newEnv()
	emails := countEscalations(env)
	signalAt(env, 10*time.Minute, approval.ApprovalData{Approver: "alice", Decision: "APPROVED"})
	env.ExecuteWorkflow(approval.EscalatingApprovalWorkflow, "req-6", time.Hour)

	require.Equal(t, "APPROVED by alice", result(t, env))
	require.Equal(t, 0, *emails)
}

func TestLateApprovalIsEscalated(t *testing.T) {
	env := newEnv()
	emails := countEscalations(env)
	signalAt(env, 2*time.Hour, approval.ApprovalData{Approver: "manager", Decision: "APPROVED"})
	env.ExecuteWorkflow(approval.EscalatingApprovalWorkflow, "req-7", time.Hour)

	require.Equal(t, "APPROVED by manager (escalated)", result(t, env))
	require.Equal(t, 1, *emails)
}

func TestEscalationTimesOut(t *testing.T) {
	env := newEnv()
	emails := countEscalations(env)
	env.ExecuteWorkflow(approval.EscalatingApprovalWorkflow, "req-8", time.Hour)

	require.Equal(t, "Escalation timeout - auto-rejected", result(t, env))
	require.Equal(t, 1, *emails)
}
