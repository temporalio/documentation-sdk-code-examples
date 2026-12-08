package slidingwindow_test

import (
	"context"
	"fmt"
	"os/exec"
	"sort"
	"sync"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/stretchr/testify/suite"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	slidingwindow "my-org/quickstart/design-patterns/sliding-window"
)

// Runs against a dev server so children signal a real parent across
// Continue-As-New, and so a child can signal a parent that has closed.
type SlidingWindowTestSuite struct {
	suite.Suite
	server *testsuite.DevServer
	client client.Client
}

func TestSlidingWindowTestSuite(t *testing.T) {
	suite.Run(t, new(SlidingWindowTestSuite))
}

func (s *SlidingWindowTestSuite) SetupSuite() {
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

func (s *SlidingWindowTestSuite) TearDownSuite() {
	if s.server != nil {
		s.NoError(s.server.Stop())
	}
}

// startWorker runs a Worker with the given ProcessRecord implementation until the test ends.
func (s *SlidingWindowTestSuite) startWorker(processRecord func(context.Context, string) error) {
	w := worker.New(s.client, slidingwindow.TaskQueue, worker.Options{})
	w.RegisterWorkflow(slidingwindow.SlidingWindowWorkflow)
	w.RegisterWorkflow(slidingwindow.RecordProcessorWorkflow)
	w.RegisterActivityWithOptions(processRecord, activity.RegisterOptions{Name: "ProcessRecord"})
	s.Require().NoError(w.Start())
	s.T().Cleanup(w.Stop)
}

func (s *SlidingWindowTestSuite) TestKeepsAtMostWindowSizeChildrenRunningAcrossContinueAsNew() {
	var mu sync.Mutex
	inFlight, maxInFlight := 0, 0
	var processed []string
	s.startWorker(func(ctx context.Context, recordID string) error {
		mu.Lock()
		inFlight++
		maxInFlight = max(maxInFlight, inFlight)
		mu.Unlock()
		time.Sleep(200 * time.Millisecond)
		mu.Lock()
		defer mu.Unlock()
		processed = append(processed, recordID)
		inFlight--
		return nil
	})

	recordIDs := make([]string, 10)
	for i := range recordIDs {
		recordIDs[i] = fmt.Sprintf("r%d", i)
	}
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	run, err := s.client.ExecuteWorkflow(ctx, client.StartWorkflowOptions{
		ID:        "sliding-window-go-" + uuid.NewString(),
		TaskQueue: slidingwindow.TaskQueue,
	}, slidingwindow.SlidingWindowWorkflow, slidingwindow.SlidingWindowInput{RecordIDs: recordIDs, WindowSize: 3})
	s.Require().NoError(err)

	// Follow the Continue-As-New chain to the run that returns.
	var total int
	s.Require().NoError(s.client.GetWorkflow(ctx, run.GetID(), "").Get(ctx, &total))
	s.Equal(10, total)

	// The parent continued as new, so the run that returned isn't the first one.
	desc, err := s.client.DescribeWorkflowExecution(ctx, run.GetID(), "")
	s.Require().NoError(err)
	s.NotEqual(run.GetRunID(), desc.WorkflowExecutionInfo.Execution.RunId)

	// Every record was processed exactly once, never more than the window at a time.
	mu.Lock()
	defer mu.Unlock()
	sort.Strings(processed)
	sort.Strings(recordIDs)
	s.Equal(recordIDs, processed)
	s.Equal(3, maxInFlight)
}

func (s *SlidingWindowTestSuite) TestChildCompletesWhenTheParentIsAlreadyClosed() {
	started := make(chan struct{})
	release := make(chan struct{})
	var once sync.Once
	s.startWorker(func(ctx context.Context, recordID string) error {
		once.Do(func() { close(started) })
		<-release
		return nil
	})

	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	parentID := "sliding-window-go-" + uuid.NewString()
	_, err := s.client.ExecuteWorkflow(ctx, client.StartWorkflowOptions{
		ID:        parentID,
		TaskQueue: slidingwindow.TaskQueue,
	}, slidingwindow.SlidingWindowWorkflow, slidingwindow.SlidingWindowInput{RecordIDs: []string{"a"}, WindowSize: 1})
	s.Require().NoError(err)
	<-started
	s.Require().NoError(s.client.TerminateWorkflow(ctx, parentID, "", "test"))
	close(release)

	// The child's signal finds no open parent, and the child ignores that.
	s.NoError(s.client.GetWorkflow(ctx, parentID+"/record-a", "").Get(ctx, nil))
}

func (s *SlidingWindowTestSuite) TestCountsEveryCompletionWhenChildrenFinishQuickly() {
	s.startWorker(func(ctx context.Context, recordID string) error { return nil })

	recordIDs := make([]string, 30)
	for i := range recordIDs {
		recordIDs[i] = fmt.Sprintf("q%d", i)
	}
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	run, err := s.client.ExecuteWorkflow(ctx, client.StartWorkflowOptions{
		ID:        "sliding-window-go-" + uuid.NewString(),
		TaskQueue: slidingwindow.TaskQueue,
	}, slidingwindow.SlidingWindowWorkflow, slidingwindow.SlidingWindowInput{RecordIDs: recordIDs, WindowSize: 3})
	s.Require().NoError(err)

	// Completion Signals arrive while the parent is starting the next child. The
	// parent must count each one, including any that arrive just before Continue-As-New.
	var total int
	s.Require().NoError(s.client.GetWorkflow(ctx, run.GetID(), "").Get(ctx, &total))
	s.Equal(30, total)
}
