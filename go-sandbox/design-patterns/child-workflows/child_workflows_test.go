package childworkflows_test

import (
	"testing"

	"github.com/stretchr/testify/suite"
	"go.temporal.io/sdk/converter"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/workflow"

	childworkflows "my-org/quickstart/design-patterns/child-workflows"
)

type ChildWorkflowsPatternTestSuite struct {
	suite.Suite
	testsuite.WorkflowTestSuite
}

func TestChildWorkflowsPatternTestSuite(t *testing.T) {
	suite.Run(t, new(ChildWorkflowsPatternTestSuite))
}

// newEnv registers every Child Workflow and records the ones that start and complete.
func (s *ChildWorkflowsPatternTestSuite) newEnv() (*testsuite.TestWorkflowEnvironment, *[]string, *[]string) {
	env := s.NewTestWorkflowEnvironment()
	env.RegisterWorkflow(childworkflows.ChildWorkflow)
	env.RegisterWorkflow(childworkflows.LongRunningChildWorkflow)
	env.RegisterWorkflow(childworkflows.ApprovalWorkflow)
	env.RegisterWorkflow(childworkflows.FulfillmentWorkflow)

	started := &[]string{}
	completed := &[]string{}
	env.SetOnChildWorkflowStartedListener(func(info *workflow.Info, _ workflow.Context, _ converter.EncodedValues) {
		*started = append(*started, info.WorkflowType.Name)
	})
	env.SetOnChildWorkflowCompletedListener(func(info *workflow.Info, _ converter.EncodedValue, _ error) {
		*completed = append(*completed, info.WorkflowType.Name)
	})
	return env, started, completed
}

func (s *ChildWorkflowsPatternTestSuite) result(env *testsuite.TestWorkflowEnvironment, valuePtr interface{}) {
	s.True(env.IsWorkflowCompleted())
	s.NoError(env.GetWorkflowError())
	if valuePtr != nil {
		s.NoError(env.GetWorkflowResult(valuePtr))
	}
}

func (s *ChildWorkflowsPatternTestSuite) Test_SyncParentWaitsForChildResult() {
	env, _, _ := s.newEnv()
	env.ExecuteWorkflow(childworkflows.ParentWorkflow, "order-1")

	var result string
	s.result(env, &result)
	s.Equal("Parent received: processed order-1", result)
}

func (s *ChildWorkflowsPatternTestSuite) Test_AsyncParentReturnsChildWorkflowID() {
	env, started, _ := s.newEnv()
	env.ExecuteWorkflow(childworkflows.AsyncParentWorkflow, "order-1")

	var childID string
	s.result(env, &childID)
	s.NotEmpty(childID)
	s.Equal([]string{"ChildWorkflow"}, *started)
}

func (s *ChildWorkflowsPatternTestSuite) Test_ParallelParentJoinsResultsInOrder() {
	env, started, _ := s.newEnv()
	env.ExecuteWorkflow(childworkflows.ParallelParentWorkflow, []string{"a", "b", "c"})

	var result string
	s.result(env, &result)
	s.Equal("processed a, processed b, processed c", result)
	s.Len(*started, 3)
}

func (s *ChildWorkflowsPatternTestSuite) Test_FireAndForgetParentCompletesBeforeChild() {
	env, started, completed := s.newEnv()
	env.ExecuteWorkflow(childworkflows.FireAndForgetParentWorkflow, "report")

	s.result(env, nil)
	s.Equal([]string{"LongRunningChildWorkflow"}, *started)
	s.Empty(*completed)
}

func (s *ChildWorkflowsPatternTestSuite) Test_ConditionalParent() {
	cases := []struct {
		name     string
		order    childworkflows.Order
		want     string
		children []string
	}{
		{
			name:     "no approval needed",
			order:    childworkflows.Order{ID: "o-1", Amount: 5000},
			want:     "Order o-1 fulfilled",
			children: []string{"FulfillmentWorkflow"},
		},
		{
			name:     "approved",
			order:    childworkflows.Order{ID: "o-2", RequiresApproval: true, Amount: 500},
			want:     "Order o-2 fulfilled",
			children: []string{"ApprovalWorkflow", "FulfillmentWorkflow"},
		},
		{
			name:     "rejected",
			order:    childworkflows.Order{ID: "o-3", RequiresApproval: true, Amount: 5000},
			want:     "Order rejected",
			children: []string{"ApprovalWorkflow"},
		},
	}
	for _, tc := range cases {
		s.Run(tc.name, func() {
			env, started, _ := s.newEnv()
			env.ExecuteWorkflow(childworkflows.ConditionalParentWorkflow, tc.order)

			var result string
			s.result(env, &result)
			s.Equal(tc.want, result)
			s.Equal(tc.children, *started)
		})
	}
}
