package continueasnew_test

import (
	"context"
	"os/exec"
	"testing"

	"github.com/stretchr/testify/suite"
	enumspb "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	continueasnew "my-org/quickstart/design-patterns/continue-as-new"
)

const taskQueue = "continue-as-new"

// Runs against a dev server that suggests Continue-As-New after 100 history
// events, so the suggestion example continues as new partway through a batch.
type ContinueAsNewTestSuite struct {
	suite.Suite
	server *testsuite.DevServer
	client client.Client
	worker worker.Worker
}

func TestContinueAsNewTestSuite(t *testing.T) {
	suite.Run(t, new(ContinueAsNewTestSuite))
}

func (s *ContinueAsNewTestSuite) SetupSuite() {
	opts := testsuite.DevServerOptions{
		LogLevel:  "error",
		ExtraArgs: []string{"--dynamic-config-value", "limit.historyCount.suggestContinueAsNew=100"},
	}
	// Use the installed Temporal CLI when there is one, instead of downloading it.
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	s.Require().NoError(err)
	s.server = server
	s.client = server.Client()

	s.worker = worker.New(s.client, taskQueue, worker.Options{})
	s.worker.RegisterWorkflow(continueasnew.DataProcessorWorkflow)
	s.worker.RegisterWorkflow(continueasnew.DataProcessorWithSuggestionWorkflow)
	s.worker.RegisterActivity(continueasnew.FetchBatch)
	s.worker.RegisterActivity(continueasnew.Process)
	s.Require().NoError(s.worker.Start())
}

func (s *ContinueAsNewTestSuite) TearDownSuite() {
	if s.worker != nil {
		s.worker.Stop()
	}
	if s.server != nil {
		s.NoError(s.server.Stop())
	}
}

// execute runs the Workflow and returns its result and how many runs it took,
// following each run's Continue-As-New event to the next.
func (s *ContinueAsNewTestSuite) execute(id string, wf interface{}) (int, int) {
	ctx := context.Background()
	run, err := s.client.ExecuteWorkflow(ctx, client.StartWorkflowOptions{ID: id, TaskQueue: taskQueue}, wf, "", 0)
	s.Require().NoError(err)
	// Get follows Continue-As-New and moves GetRunID to the last run, so keep the first one.
	firstRunID := run.GetRunID()
	var total int
	s.Require().NoError(run.Get(ctx, &total))

	runs := 1
	for runID := firstRunID; ; runs++ {
		iter := s.client.GetWorkflowHistory(ctx, id, runID, false, enumspb.HISTORY_EVENT_FILTER_TYPE_CLOSE_EVENT)
		event, err := iter.Next()
		s.Require().NoError(err)
		next := event.GetWorkflowExecutionContinuedAsNewEventAttributes().GetNewExecutionRunId()
		if next == "" {
			return total, runs
		}
		runID = next
	}
}

func (s *ContinueAsNewTestSuite) Test_FullBatchesContinueAsNewUntilTheDataRunsOut() {
	total, runs := s.execute("data-go-batch", continueasnew.DataProcessorWorkflow)

	s.Equal(continueasnew.TotalRecords, total)
	s.Equal(3, runs, "100 + 100 + 50 records")
}

func (s *ContinueAsNewTestSuite) Test_SuggestionContinuesAsNewWithoutLosingRecords() {
	total, runs := s.execute("data-go-suggested", continueasnew.DataProcessorWithSuggestionWorkflow)

	s.Equal(continueasnew.TotalRecords, total)
	s.Greater(runs, 1)
}
