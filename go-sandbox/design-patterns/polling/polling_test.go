package polling_test

import (
	"context"
	"testing"
	"time"

	"github.com/stretchr/testify/suite"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/converter"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/workflow"

	"my-org/quickstart/design-patterns/polling/frequent"
	"my-org/quickstart/design-patterns/polling/infrequent"
	"my-org/quickstart/design-patterns/polling/periodicsequence"
	"my-org/quickstart/design-patterns/polling/service"
)

type PollingTestSuite struct {
	suite.Suite
	testsuite.WorkflowTestSuite
}

func TestPollingTestSuite(t *testing.T) {
	suite.Run(t, new(PollingTestSuite))
}

func (s *PollingTestSuite) result(env *testsuite.TestWorkflowEnvironment) string {
	s.True(env.IsWorkflowCompleted())
	s.NoError(env.GetWorkflowError())
	var result string
	s.NoError(env.GetWorkflowResult(&result))
	return result
}

// countAttempts counts Activity attempts, including retries.
func countAttempts(env *testsuite.TestWorkflowEnvironment) *int {
	attempts := 0
	env.SetOnActivityStartedListener(func(*activity.Info, context.Context, converter.EncodedValues) { attempts++ })
	return &attempts
}

func (s *PollingTestSuite) Test_FrequentPollingLoopsInsideOneActivity() {
	service.Shared.Reset(3)
	env := s.NewTestWorkflowEnvironment()
	env.RegisterActivity(frequent.DoPoll)
	attempts := countAttempts(env)
	env.ExecuteWorkflow(frequent.FrequentPollingWorkflow)

	s.Equal("COMPLETED", s.result(env))
	s.Equal(3, service.Shared.Calls())
	s.Equal(1, *attempts, "all three checks happen in one Activity attempt")
}

func (s *PollingTestSuite) Test_InfrequentPollingRetriesOnAFixedInterval() {
	service.Shared.Reset(3)
	env := s.NewTestWorkflowEnvironment()
	env.RegisterActivity(infrequent.DoPoll)
	attempts := countAttempts(env)
	start := env.Now()
	env.ExecuteWorkflow(infrequent.InfrequentPollingWorkflow)

	s.Equal("COMPLETED", s.result(env))
	s.Equal(3, *attempts, "one check per attempt")
	s.Equal(2*time.Minute, env.Now().Sub(start), "two 60-second retry intervals")
}

func (s *PollingTestSuite) Test_PeriodicSequenceContinuesAsNewAfterTenAttempts() {
	service.Shared.Reset(12)
	env := s.NewTestWorkflowEnvironment()
	env.RegisterWorkflow(periodicsequence.PollingChildWorkflow)
	env.RegisterActivity(periodicsequence.DoPoll)
	childRuns := 0
	env.SetOnChildWorkflowStartedListener(func(*workflow.Info, workflow.Context, converter.EncodedValues) { childRuns++ })
	env.ExecuteWorkflow(periodicsequence.PeriodicPollingWorkflow)

	s.Equal("COMPLETED", s.result(env))
	s.Equal(12, service.Shared.Calls())
	s.Equal(2, childRuns, "the child continued as new once, after 10 attempts")
}
