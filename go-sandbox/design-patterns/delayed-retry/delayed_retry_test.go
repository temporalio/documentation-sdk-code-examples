package delayedretry_test

import (
	"context"
	"math"
	"os/exec"
	"sync"
	"testing"
	"time"

	"github.com/stretchr/testify/suite"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	delayedretry "my-org/quickstart/design-patterns/delayed-retry"
)

// Runs on a real dev server so the delays between attempts can be measured in real time.
type DelayedRetryTestSuite struct {
	suite.Suite
	server *testsuite.DevServer
	client client.Client
	worker worker.Worker

	mu      sync.Mutex
	started []time.Time
}

func TestDelayedRetryTestSuite(t *testing.T) {
	suite.Run(t, new(DelayedRetryTestSuite))
}

func (s *DelayedRetryTestSuite) record() {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.started = append(s.started, time.Now())
}

func (s *DelayedRetryTestSuite) SetupSuite() {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	// Use the installed Temporal CLI when there is one, instead of downloading it.
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	s.Require().NoError(err)
	s.server = server
	s.client = server.Client()

	// Wrap the Activities to record when each attempt started.
	s.worker = worker.New(s.client, "delayed-retry", worker.Options{})
	s.worker.RegisterWorkflow(delayedretry.ApiWorkflow)
	s.worker.RegisterWorkflow(delayedretry.ProcessWorkflow)
	s.worker.RegisterActivityWithOptions(func(ctx context.Context, endpoint string) (string, error) {
		s.record()
		return delayedretry.CallApi(ctx, endpoint)
	}, activity.RegisterOptions{Name: "CallApi"})
	s.worker.RegisterActivityWithOptions(func(ctx context.Context, input string) (string, error) {
		s.record()
		return delayedretry.Process(ctx, input)
	}, activity.RegisterOptions{Name: "Process"})
	s.Require().NoError(s.worker.Start())
}

func (s *DelayedRetryTestSuite) TearDownSuite() {
	if s.worker != nil {
		s.worker.Stop()
	}
	if s.server != nil {
		s.NoError(s.server.Stop())
	}
}

// run executes the Workflow and returns its result and the whole seconds between attempts.
func (s *DelayedRetryTestSuite) run(wf interface{}, arg string) (string, []int) {
	s.started = nil
	ctx := context.Background()
	run, err := s.client.ExecuteWorkflow(ctx, client.StartWorkflowOptions{TaskQueue: "delayed-retry"}, wf, arg)
	s.Require().NoError(err)
	var result string
	s.Require().NoError(run.Get(ctx, &result))

	s.mu.Lock()
	defer s.mu.Unlock()
	var delays []int
	for i := 1; i < len(s.started); i++ {
		delays = append(delays, int(math.Round(s.started[i].Sub(s.started[i-1]).Seconds())))
	}
	return result, delays
}

func (s *DelayedRetryTestSuite) Test_RetryAfterHeaderSetsTheNextRetryDelay() {
	result, delays := s.run(delayedretry.ApiWorkflow, "https://api.example.com/rate-limited/5")

	s.Equal("response from https://api.example.com/rate-limited/5", result)
	s.Equal([]int{5}, delays, "not the RetryPolicy's 1 second")
}

func (s *DelayedRetryTestSuite) Test_WithoutTheHeaderTheRetryPolicyIntervalApplies() {
	result, delays := s.run(delayedretry.ApiWorkflow, "https://api.example.com/rate-limited")

	s.Equal("response from https://api.example.com/rate-limited", result)
	s.Equal([]int{1}, delays)
}

func (s *DelayedRetryTestSuite) Test_DelayGrowsWithTheAttemptNumber() {
	delayedretry.SetDownstreamFailures(2)
	result, delays := s.run(delayedretry.ProcessWorkflow, "job-1")

	s.Equal("processed job-1", result)
	s.Equal([]int{3, 6}, delays)
}
