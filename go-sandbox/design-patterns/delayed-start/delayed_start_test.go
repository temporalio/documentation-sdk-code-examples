package delayedstart_test

import (
	"context"
	"os/exec"
	"testing"
	"time"

	"github.com/stretchr/testify/suite"
	enumspb "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	delayedstart "my-org/quickstart/design-patterns/delayed-start"
)

// Start delays are server behavior, so these tests run against a dev server.
// They check the delay recorded on the execution instead of waiting it out.
type DelayedStartTestSuite struct {
	suite.Suite
	server *testsuite.DevServer
	client client.Client
	worker worker.Worker
}

func TestDelayedStartTestSuite(t *testing.T) {
	suite.Run(t, new(DelayedStartTestSuite))
}

func (s *DelayedStartTestSuite) SetupSuite() {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	// Use the installed Temporal CLI when there is one, instead of downloading it.
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	s.Require().NoError(err)
	s.server = server
	s.client = server.Client()

	s.worker = worker.New(s.client, delayedstart.TaskQueue, worker.Options{})
	s.worker.RegisterWorkflow(delayedstart.DelayedStartWorkflow)
	s.worker.RegisterWorkflow(delayedstart.NotificationWorkflow)
	s.worker.RegisterWorkflow(delayedstart.DelayedOrderWorkflow)
	s.Require().NoError(s.worker.Start())
}

func (s *DelayedStartTestSuite) TearDownSuite() {
	if s.worker != nil {
		s.worker.Stop()
	}
	if s.server != nil {
		s.NoError(s.server.Stop())
	}
}

// delay returns the start delay recorded on the execution and whether any
// Workflow Task has started yet.
func (s *DelayedStartTestSuite) delay(workflowID, runID string) (time.Duration, bool) {
	iter := s.client.GetWorkflowHistory(context.Background(), workflowID, runID, false, enumspb.HISTORY_EVENT_FILTER_TYPE_ALL_EVENT)
	var backoff time.Duration
	taskStarted := false
	for iter.HasNext() {
		event, err := iter.Next()
		s.Require().NoError(err)
		if attrs := event.GetWorkflowExecutionStartedEventAttributes(); attrs != nil {
			backoff = attrs.GetFirstWorkflowTaskBackoff().AsDuration()
		}
		if event.EventType == enumspb.EVENT_TYPE_WORKFLOW_TASK_STARTED {
			taskStarted = true
		}
	}
	return backoff, taskStarted
}

func (s *DelayedStartTestSuite) Test_StartDelayCreatesTheWorkflowWithoutRunningIt() {
	run, err := delayedstart.StartDelayedWorkflow(s.client)
	s.Require().NoError(err)

	backoff, taskStarted := s.delay(run.GetID(), run.GetRunID())
	s.Equal(30*time.Second, backoff)
	time.Sleep(time.Second)
	_, taskStarted = s.delay(run.GetID(), run.GetRunID())
	s.False(taskStarted, "no Workflow code runs during the delay")

	s.Require().NoError(s.client.TerminateWorkflow(context.Background(), run.GetID(), "", "test cleanup"))
}

func (s *DelayedStartTestSuite) Test_NotificationIsDelayedOneHour() {
	run, err := delayedstart.ScheduleNotification(s.client)
	s.Require().NoError(err)

	backoff, _ := s.delay(run.GetID(), run.GetRunID())
	s.Equal(time.Hour, backoff)

	s.Require().NoError(s.client.TerminateWorkflow(context.Background(), run.GetID(), "", "test cleanup"))
}

func (s *DelayedStartTestSuite) Test_RegularSignalWaitsButSignalWithStartBypassesTheDelay() {
	ctx := context.Background()
	options := client.StartWorkflowOptions{ID: "order-go-1", TaskQueue: delayedstart.TaskQueue, StartDelay: time.Hour}
	run, err := s.client.ExecuteWorkflow(ctx, options, delayedstart.DelayedOrderWorkflow, "order-1")
	s.Require().NoError(err)

	// A regular Signal is buffered; the Workflow still hasn't run.
	s.Require().NoError(s.client.SignalWorkflow(ctx, "order-go-1", "", "cancel", nil))
	time.Sleep(time.Second)
	_, taskStarted := s.delay("order-go-1", run.GetRunID())
	s.False(taskStarted)

	// Signal-With-Start ends the delay, and the Workflow sees both cancel Signals.
	_, err = s.client.SignalWithStartWorkflow(ctx, "order-go-1", "cancel", nil, options, delayedstart.DelayedOrderWorkflow, "order-1")
	s.Require().NoError(err)
	s.Require().NoError(run.Get(ctx, nil))

	value, err := s.client.QueryWorkflow(ctx, "order-go-1", "", "getStatus")
	s.Require().NoError(err)
	var status string
	s.Require().NoError(value.Get(&status))
	s.Equal("CANCELLED", status)
}

func (s *DelayedStartTestSuite) Test_OrderWithoutCancelIsProcessed() {
	ctx := context.Background()
	run, err := s.client.ExecuteWorkflow(ctx, client.StartWorkflowOptions{ID: "order-go-2", TaskQueue: delayedstart.TaskQueue}, delayedstart.DelayedOrderWorkflow, "order-2")
	s.Require().NoError(err)
	s.Require().NoError(run.Get(ctx, nil))

	value, err := s.client.QueryWorkflow(ctx, "order-go-2", "", "getStatus")
	s.Require().NoError(err)
	var status string
	s.Require().NoError(value.Get(&status))
	s.Equal("COMPLETED", status)
}
