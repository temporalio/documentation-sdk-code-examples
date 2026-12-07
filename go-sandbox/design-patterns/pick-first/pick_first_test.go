package pickfirst_test

import (
	"context"
	"errors"
	"os/exec"
	"sync"
	"testing"
	"time"

	"github.com/stretchr/testify/suite"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	pickfirst "my-org/quickstart/design-patterns/pick-first"
)

const taskQueue = "pick-first-pattern"

// The unit-test environment resolves a cancelled Activity at once, even with
// WaitForCancellation, so these tests run against a real dev server.
type PickFirstTestSuite struct {
	suite.Suite
	server *testsuite.DevServer
	client client.Client
}

func TestPickFirstTestSuite(t *testing.T) {
	suite.Run(t, new(PickFirstTestSuite))
}

func (s *PickFirstTestSuite) SetupSuite() {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	// Use the installed Temporal CLI when there is one, instead of downloading it.
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	s.Require().NoError(err)
	s.server = server
	s.client = server.Client()
}

func (s *PickFirstTestSuite) TearDownSuite() {
	if s.server != nil {
		s.NoError(s.server.Stop())
	}
}

// race makes the winner branch return at once and runs the real SampleActivity
// for every other branch, recording which of those handled cancellation.
type race struct {
	winner    string
	winnerErr error
	mu        sync.Mutex
	cancelled []string
}

func (r *race) activity(ctx context.Context, branchID string) (string, error) {
	if branchID == r.winner {
		if r.winnerErr != nil {
			return "", r.winnerErr
		}
		return "Branch " + branchID + " completed", nil
	}
	result, err := pickfirst.SampleActivity(ctx, branchID)
	if errors.Is(err, context.Canceled) {
		r.mu.Lock()
		r.cancelled = append(r.cancelled, branchID)
		r.mu.Unlock()
	}
	return result, err
}

func (r *race) cancelledBranches() []string {
	r.mu.Lock()
	defer r.mu.Unlock()
	return append([]string(nil), r.cancelled...)
}

// run starts a Worker with the race Activity, executes the Workflow, and returns its result.
func (s *PickFirstTestSuite) run(r *race, wf interface{}) (string, error) {
	w := worker.New(s.client, taskQueue, worker.Options{})
	w.RegisterWorkflow(pickfirst.PickFirstWorkflow)
	w.RegisterWorkflow(pickfirst.PickFirstWithCleanup)
	w.RegisterActivityWithOptions(r.activity, activity.RegisterOptions{Name: "SampleActivity"})
	s.Require().NoError(w.Start())
	s.T().Cleanup(func() {
		// Give an abandoned loser time to see its cancellation before the Worker stops.
		s.Eventually(func() bool { return len(r.cancelledBranches()) > 0 || r.winnerErr != nil }, 15*time.Second, 100*time.Millisecond)
		w.Stop()
	})

	run, err := s.client.ExecuteWorkflow(context.Background(), client.StartWorkflowOptions{TaskQueue: taskQueue}, wf)
	s.Require().NoError(err)
	var result string
	err = run.Get(context.Background(), &result)
	return result, err
}

func (s *PickFirstTestSuite) Test_PickFirstReturnsWinnerAndCancelsTheOther() {
	r := &race{winner: "option1"}
	result, err := s.run(r, pickfirst.PickFirstWorkflow)

	s.NoError(err)
	s.Equal("Branch option1 completed", result)
	s.Eventually(func() bool { return len(r.cancelledBranches()) == 1 }, 15*time.Second, 100*time.Millisecond)
	s.Equal([]string{"option2"}, r.cancelledBranches())
}

func (s *PickFirstTestSuite) Test_PickFirstReturnsTheWinnersError() {
	r := &race{winner: "option2", winnerErr: temporal.NewNonRetryableApplicationError("option2 failed", "Failed", nil)}
	_, err := s.run(r, pickfirst.PickFirstWorkflow)

	s.ErrorContains(err, "option2 failed")
}

func (s *PickFirstTestSuite) Test_PickFirstWithCleanupWaitsForTheCancelledActivity() {
	r := &race{winner: "branch2"}
	result, err := s.run(r, pickfirst.PickFirstWithCleanup)

	s.NoError(err)
	s.Equal("Branch branch2 completed", result)
	// The Workflow waited, so branch1 had already handled its cancellation when it returned.
	s.Equal([]string{"branch1"}, r.cancelledBranches())
}
