package transfer_test

import (
	"context"
	"os/exec"
	"sync"
	"testing"
	"time"

	"github.com/stretchr/testify/suite"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/converter"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	transfer "my-org/quickstart/design-patterns/resumable-activity"
)

const taskQueue = "resumable-activity"

// Runs on a dev server with the TransferStatus Search Attribute registered.
type ResumableActivityTestSuite struct {
	suite.Suite
	server *testsuite.DevServer
	client client.Client
	worker worker.Worker

	mu       sync.Mutex
	accounts []string
}

func TestResumableActivityTestSuite(t *testing.T) {
	suite.Run(t, new(ResumableActivityTestSuite))
}

func (s *ResumableActivityTestSuite) SetupSuite() {
	opts := testsuite.DevServerOptions{
		LogLevel:  "error",
		ExtraArgs: []string{"--search-attribute", "TransferStatus=Keyword"},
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
	s.worker.RegisterWorkflow(transfer.TransferWorkflow)
	// Record the account each attempt transfers to.
	s.worker.RegisterActivityWithOptions(func(ctx context.Context, input transfer.TransferInput) (string, error) {
		s.mu.Lock()
		s.accounts = append(s.accounts, input.ToAccount)
		s.mu.Unlock()
		return transfer.ExecuteTransfer(ctx, input)
	}, activity.RegisterOptions{Name: "ExecuteTransfer"})
	s.Require().NoError(s.worker.Start())
}

func (s *ResumableActivityTestSuite) TearDownSuite() {
	if s.worker != nil {
		s.worker.Stop()
	}
	if s.server != nil {
		s.NoError(s.server.Stop())
	}
}

func (s *ResumableActivityTestSuite) attempted() []string {
	s.mu.Lock()
	defer s.mu.Unlock()
	return append([]string(nil), s.accounts...)
}

func (s *ResumableActivityTestSuite) status(id string) string {
	value, err := s.client.QueryWorkflow(context.Background(), id, "", "getStatus")
	s.Require().NoError(err)
	var status string
	s.Require().NoError(value.Get(&status))
	return status
}

func (s *ResumableActivityTestSuite) waitForStatus(id, status string) {
	s.Eventually(func() bool { return s.status(id) == status }, 10*time.Second, 100*time.Millisecond)
}

func (s *ResumableActivityTestSuite) start(id string) client.WorkflowRun {
	s.mu.Lock()
	s.accounts = nil
	s.mu.Unlock()
	run, err := s.client.ExecuteWorkflow(context.Background(), client.StartWorkflowOptions{ID: id, TaskQueue: taskQueue},
		transfer.TransferWorkflow, transfer.TransferInput{FromAccount: "account-1", ToAccount: "invalid-account", Amount: 500})
	s.Require().NoError(err)
	return run
}

func (s *ResumableActivityTestSuite) signal(id, name string, arg interface{}) {
	s.Require().NoError(s.client.SignalWorkflow(context.Background(), id, "", name, arg))
}

func (s *ResumableActivityTestSuite) Test_ParksForACorrectionThenCompletesAfterApproval() {
	run := s.start("transfer-go-1")

	s.waitForStatus("transfer-go-1", "AWAITING_CORRECTION")
	// The error is non-retryable, so the Workflow parked after a single attempt.
	s.Equal([]string{"invalid-account"}, s.attempted())
	desc, err := s.client.DescribeWorkflowExecution(context.Background(), "transfer-go-1", "")
	s.Require().NoError(err)
	var transferStatus string
	s.Require().NoError(converter.GetDefaultDataConverter().FromPayload(
		desc.WorkflowExecutionInfo.SearchAttributes.IndexedFields["TransferStatus"], &transferStatus))
	s.Equal("AWAITING_CORRECTION", transferStatus)

	s.signal("transfer-go-1", "retryWithCorrection", "account-123")
	s.waitForStatus("transfer-go-1", "AWAITING_APPROVAL")
	s.Equal([]string{"invalid-account", "account-123"}, s.attempted())

	s.signal("transfer-go-1", "approve", true)
	var result string
	s.Require().NoError(run.Get(context.Background(), &result))
	s.Equal("Transfer of 500.00 to account-123 completed", result)
}

func (s *ResumableActivityTestSuite) Test_ClientCanRejectTheCorrectedTransfer() {
	run := s.start("transfer-go-2")
	s.waitForStatus("transfer-go-2", "AWAITING_CORRECTION")
	s.signal("transfer-go-2", "retryWithCorrection", "account-123")
	s.waitForStatus("transfer-go-2", "AWAITING_APPROVAL")

	s.signal("transfer-go-2", "approve", false)
	var result string
	s.Require().NoError(run.Get(context.Background(), &result))
	s.Equal("Transfer rejected by client", result)
}
