package earlyreturn_test

import (
	"context"
	"os/exec"
	"strings"
	"testing"

	"github.com/google/uuid"
	"github.com/stretchr/testify/suite"
	enumspb "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	earlyreturn "my-org/quickstart/design-patterns/early-return"
)

// Update-with-Start goes through the client, so these tests run on a dev server.
type EarlyReturnTestSuite struct {
	suite.Suite
	server *testsuite.DevServer
	client client.Client
	worker worker.Worker
}

func TestEarlyReturnTestSuite(t *testing.T) {
	suite.Run(t, new(EarlyReturnTestSuite))
}

func (s *EarlyReturnTestSuite) SetupSuite() {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	// Use the installed Temporal CLI when there is one, instead of downloading it.
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	s.Require().NoError(err)
	s.server = server
	s.client = server.Client()

	s.worker = worker.New(s.client, earlyreturn.TaskQueue, worker.Options{})
	s.worker.RegisterWorkflow(earlyreturn.Workflow)
	s.worker.RegisterActivity(earlyreturn.CompleteTransaction)
	s.worker.RegisterActivity(earlyreturn.CancelTransaction)
	s.Require().NoError(s.worker.Start())
}

func (s *EarlyReturnTestSuite) TearDownSuite() {
	if s.worker != nil {
		s.worker.Stop()
	}
	if s.server != nil {
		s.NoError(s.server.Stop())
	}
}

func (s *EarlyReturnTestSuite) Test_ReturnsTheTransactionBeforeTheWorkflowCompletes() {
	ctx := context.Background()
	workflowID := "transaction-" + uuid.NewString()

	tx, err := earlyreturn.StartTransaction(ctx, s.client, earlyreturn.TransactionRequest{Amount: 10, Currency: "USD"}, workflowID)

	s.Require().NoError(err)
	s.True(strings.HasPrefix(tx.ID, "tx-"))
	s.Equal("INITIALIZED", tx.Status)
	// The completion step is still running when the caller gets the transaction.
	desc, err := s.client.DescribeWorkflowExecution(ctx, workflowID, "")
	s.Require().NoError(err)
	s.Equal(enumspb.WORKFLOW_EXECUTION_STATUS_RUNNING, desc.WorkflowExecutionInfo.Status)

	var final earlyreturn.Transaction
	s.Require().NoError(s.client.GetWorkflow(ctx, workflowID, "").Get(ctx, &final))
	s.Equal(tx, final)
}

func (s *EarlyReturnTestSuite) Test_FailedInitializationFailsTheUpdateAndCancels() {
	ctx := context.Background()
	workflowID := "transaction-" + uuid.NewString()

	_, err := earlyreturn.StartTransaction(ctx, s.client, earlyreturn.TransactionRequest{Amount: 0, Currency: "USD"}, workflowID)

	s.ErrorContains(err, "invalid amount")
	// The Workflow ran the cancellation step and completed without a transaction.
	var final *earlyreturn.Transaction
	s.Require().NoError(s.client.GetWorkflow(ctx, workflowID, "").Get(ctx, &final))
	s.Nil(final)
}
