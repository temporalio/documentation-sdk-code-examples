package updatabletimer_test

import (
	"testing"
	"time"

	"github.com/stretchr/testify/suite"
	"go.temporal.io/sdk/testsuite"

	updatabletimer "my-org/quickstart/design-patterns/updatable-timer"
)

type UpdatableTimerTestSuite struct {
	suite.Suite
	testsuite.WorkflowTestSuite
}

func TestUpdatableTimerTestSuite(t *testing.T) {
	suite.Run(t, new(UpdatableTimerTestSuite))
}

// run executes the Workflow and returns its result and how long it ran in Workflow time.
func (s *UpdatableTimerTestSuite) run(env *testsuite.TestWorkflowEnvironment, wf interface{}, deadline time.Time) (string, time.Duration) {
	start := env.Now()
	env.ExecuteWorkflow(wf, deadline)
	s.True(env.IsWorkflowCompleted())
	s.NoError(env.GetWorkflowError())
	var status string
	s.NoError(env.GetWorkflowResult(&status))
	return status, env.Now().Sub(start)
}

func (s *UpdatableTimerTestSuite) Test_ApprovalBeforeTheDeadline() {
	env := s.NewTestWorkflowEnvironment()
	env.RegisterDelayedCallback(func() { env.SignalWorkflow("approve", nil) }, 10*time.Minute)

	status, elapsed := s.run(env, updatabletimer.ApprovalWorkflow, env.Now().Add(time.Hour))

	s.Equal("APPROVED", status)
	s.Equal(10*time.Minute, elapsed)
}

func (s *UpdatableTimerTestSuite) Test_NoApprovalByTheDeadline() {
	env := s.NewTestWorkflowEnvironment()

	status, elapsed := s.run(env, updatabletimer.ApprovalWorkflow, env.Now().Add(time.Hour))

	s.Equal("REJECTED", status)
	s.Equal(time.Hour, elapsed)
}

func (s *UpdatableTimerTestSuite) Test_EachExtensionMovesTheDeadline() {
	env := s.NewTestWorkflowEnvironment()
	start := env.Now()
	env.RegisterDelayedCallback(func() { env.SignalWorkflow("extendDeadline", start.Add(2*time.Hour)) }, 30*time.Minute)
	env.RegisterDelayedCallback(func() { env.SignalWorkflow("extendDeadline", start.Add(3*time.Hour)) }, 90*time.Minute)

	status, elapsed := s.run(env, updatabletimer.MultiExtensionApprovalWorkflow, start.Add(time.Hour))

	s.Equal("REJECTED", status)
	s.Equal(3*time.Hour, elapsed)
}

func (s *UpdatableTimerTestSuite) Test_ApprovalIsCheckedWhenTheTimerExpires() {
	env := s.NewTestWorkflowEnvironment()
	start := env.Now()
	env.RegisterDelayedCallback(func() { env.SignalWorkflow("extendDeadline", start.Add(2*time.Hour)) }, 30*time.Minute)
	env.RegisterDelayedCallback(func() { env.SignalWorkflow("approve", nil) }, 45*time.Minute)

	status, elapsed := s.run(env, updatabletimer.MultiExtensionApprovalWorkflow, start.Add(time.Hour))

	s.Equal("APPROVED", status)
	s.Equal(2*time.Hour, elapsed, "the Workflow still waits for the extended deadline")
}
