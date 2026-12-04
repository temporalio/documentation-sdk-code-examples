package parallelexecution_test

import (
	"context"
	"sync"
	"testing"
	"time"

	"github.com/stretchr/testify/suite"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/testsuite"

	parallelexecution "my-org/quickstart/design-patterns/parallel-execution"
)

type ParallelExecutionTestSuite struct {
	suite.Suite
	testsuite.WorkflowTestSuite
}

func TestParallelExecutionTestSuite(t *testing.T) {
	suite.Run(t, new(ParallelExecutionTestSuite))
}

// concurrency wraps Process and records the most Activities running at once.
type concurrency struct {
	mu       sync.Mutex
	inFlight int
	max      int
}

func (c *concurrency) process(ctx context.Context, item string) (string, error) {
	c.mu.Lock()
	c.inFlight++
	if c.inFlight > c.max {
		c.max = c.inFlight
	}
	c.mu.Unlock()

	time.Sleep(100 * time.Millisecond)

	c.mu.Lock()
	c.inFlight--
	c.mu.Unlock()
	return parallelexecution.Process(ctx, item)
}

func (s *ParallelExecutionTestSuite) newEnv() (*testsuite.TestWorkflowEnvironment, *concurrency) {
	env := s.NewTestWorkflowEnvironment()
	c := &concurrency{}
	env.RegisterActivityWithOptions(c.process, activity.RegisterOptions{Name: "Process"})
	return env, c
}

func (s *ParallelExecutionTestSuite) Test_ProcessInParallelRunsEveryActivityAtOnce() {
	env, c := s.newEnv()
	env.ExecuteWorkflow(parallelexecution.ProcessInParallel, []string{"a", "b", "c", "d"})

	s.True(env.IsWorkflowCompleted())
	s.NoError(env.GetWorkflowError())
	var results []string
	s.NoError(env.GetWorkflowResult(&results))
	s.Equal([]string{"processed a", "processed b", "processed c", "processed d"}, results)
	s.Equal(4, c.max)
}

func (s *ParallelExecutionTestSuite) Test_ProcessInParallelFailsOnFirstError() {
	env, _ := s.newEnv()
	env.ExecuteWorkflow(parallelexecution.ProcessInParallel, []string{"a", "invalid-b"})

	s.True(env.IsWorkflowCompleted())
	s.Error(env.GetWorkflowError())
}

func (s *ParallelExecutionTestSuite) Test_ProcessBatchLimitsConcurrency() {
	env, c := s.newEnv()
	env.ExecuteWorkflow(parallelexecution.ProcessBatch, []string{"a", "b", "c", "d", "e"}, 2)

	s.True(env.IsWorkflowCompleted())
	s.NoError(env.GetWorkflowError())
	var results []string
	s.NoError(env.GetWorkflowResult(&results))
	s.Equal([]string{"processed a", "processed b", "processed c", "processed d", "processed e"}, results)
	s.Equal(2, c.max)
}

func (s *ParallelExecutionTestSuite) Test_ProcessWithErrorHandlingKeepsPartialResults() {
	env, _ := s.newEnv()
	env.ExecuteWorkflow(parallelexecution.ProcessWithErrorHandling, []string{"a", "invalid-b", "c"})

	s.True(env.IsWorkflowCompleted())
	s.NoError(env.GetWorkflowError())
	var results []parallelexecution.Result
	s.NoError(env.GetWorkflowResult(&results))
	s.Len(results, 3)
	s.Equal(parallelexecution.Result{Item: "a", Output: "processed a"}, results[0])
	s.Equal("invalid-b", results[1].Item)
	s.Empty(results[1].Output)
	s.Contains(results[1].Error, "cannot process invalid-b")
	s.Equal(parallelexecution.Result{Item: "c", Output: "processed c"}, results[2])
}
