package earlyreturnlocal_test

import (
	"context"
	"os/exec"
	"slices"
	"strings"
	"sync"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/stretchr/testify/suite"
	enumspb "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	earlyreturnlocal "my-org/quickstart/design-patterns/early-return-local-activities"
)

// Runs against a dev server, which serves Update-with-Start and Event History.
type EarlyReturnLocalTestSuite struct {
	suite.Suite
	server *testsuite.DevServer
	client client.Client
	mu     sync.Mutex
	calls  []string
}

func TestEarlyReturnLocalTestSuite(t *testing.T) {
	suite.Run(t, new(EarlyReturnLocalTestSuite))
}

func (s *EarlyReturnLocalTestSuite) SetupSuite() {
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

func (s *EarlyReturnLocalTestSuite) TearDownSuite() {
	if s.server != nil {
		s.NoError(s.server.Stop())
	}
}

func (s *EarlyReturnLocalTestSuite) record(call string) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.calls = append(s.calls, call)
}

func (s *EarlyReturnLocalTestSuite) recorded() []string {
	s.mu.Lock()
	defer s.mu.Unlock()
	return append([]string{}, s.calls...)
}

// startWorker runs a Worker until the test ends.
func (s *EarlyReturnLocalTestSuite) startWorker() {
	s.mu.Lock()
	s.calls = nil
	s.mu.Unlock()
	w := worker.New(s.client, earlyreturnlocal.TaskQueue, worker.Options{})
	w.RegisterWorkflow(earlyreturnlocal.TransactionWorkflow)
	w.RegisterActivity(earlyreturnlocal.ValidateTransaction)
	w.RegisterActivity(earlyreturnlocal.InitTransaction)
	w.RegisterActivityWithOptions(func(ctx context.Context, tx earlyreturnlocal.Transaction) error {
		s.record("complete")
		return earlyreturnlocal.CompleteTransaction(ctx, tx)
	}, activity.RegisterOptions{Name: "CompleteTransaction"})
	w.RegisterActivityWithOptions(func(ctx context.Context, tx earlyreturnlocal.Transaction) error {
		s.record("cancel " + tx.Status)
		return nil
	}, activity.RegisterOptions{Name: "CancelTransaction"})
	s.Require().NoError(w.Start())
	s.T().Cleanup(w.Stop)
}

func (s *EarlyReturnLocalTestSuite) startTransaction(ctx context.Context, req earlyreturnlocal.TransactionRequest, workflowID string) (earlyreturnlocal.Transaction, error) {
	startOp := s.client.NewWithStartWorkflowOperation(client.StartWorkflowOptions{
		ID:                       workflowID,
		TaskQueue:                earlyreturnlocal.TaskQueue,
		WorkflowIDConflictPolicy: enumspb.WORKFLOW_ID_CONFLICT_POLICY_FAIL,
	}, earlyreturnlocal.TransactionWorkflow, req)
	update, err := s.client.UpdateWithStartWorkflow(ctx, client.UpdateWithStartWorkflowOptions{
		StartWorkflowOperation: startOp,
		UpdateOptions: client.UpdateWorkflowOptions{
			UpdateName:   "getResult",
			Args:         []interface{}{req},
			WaitForStage: client.WorkflowUpdateStageCompleted,
		},
	})
	if err != nil {
		return earlyreturnlocal.Transaction{}, err
	}
	var tx earlyreturnlocal.Transaction
	err = update.Get(ctx, &tx)
	return tx, err
}

func (s *EarlyReturnLocalTestSuite) TestReturnsAfterPhase1WhilePhase2Runs() {
	s.startWorker()
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	workflowID := "tx-go-" + uuid.NewString()
	tx, err := s.startTransaction(ctx, earlyreturnlocal.TransactionRequest{Amount: 10, Currency: "USD"}, workflowID)
	s.Require().NoError(err)
	s.True(strings.HasPrefix(tx.ID, "tx-"))
	s.Equal("INITIALIZED", tx.Status)

	// Settlement is still running when the caller gets the transaction.
	desc, err := s.client.DescribeWorkflowExecution(ctx, workflowID, "")
	s.Require().NoError(err)
	s.Equal(enumspb.WORKFLOW_EXECUTION_STATUS_RUNNING, desc.WorkflowExecutionInfo.Status)
	s.Require().NoError(s.client.GetWorkflow(ctx, workflowID, "").Get(ctx, nil))
	s.Equal([]string{"complete"}, s.recorded())

	var events []enumspb.EventType
	iter := s.client.GetWorkflowHistory(ctx, workflowID, "", false, enumspb.HISTORY_EVENT_FILTER_TYPE_ALL_EVENT)
	for iter.HasNext() {
		event, err := iter.Next()
		s.Require().NoError(err)
		events = append(events, event.EventType)
	}
	count := func(events []enumspb.EventType, t enumspb.EventType) int {
		n := 0
		for _, e := range events {
			if e == t {
				n++
			}
		}
		return n
	}
	updateCompleted := slices.Index(events, enumspb.EVENT_TYPE_WORKFLOW_EXECUTION_UPDATE_COMPLETED)
	// Both Phase 1 Local Activities ran, as markers, in the first Workflow Task. That
	// task also scheduled Phase 2 and completed the Update, before Phase 2 finished.
	s.Equal(2, count(events, enumspb.EVENT_TYPE_MARKER_RECORDED))
	s.Equal(1, count(events[:updateCompleted], enumspb.EVENT_TYPE_WORKFLOW_TASK_COMPLETED))
	s.Less(updateCompleted, slices.Index(events, enumspb.EVENT_TYPE_ACTIVITY_TASK_COMPLETED))
}

func (s *EarlyReturnLocalTestSuite) TestFailedValidationFailsTheUpdateWithoutCompensation() {
	s.startWorker()
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	workflowID := "tx-go-" + uuid.NewString()
	_, err := s.startTransaction(ctx, earlyreturnlocal.TransactionRequest{Amount: 0, Currency: "USD"}, workflowID)
	s.Require().Error(err)
	s.Contains(err.Error(), "invalid amount")
	s.Require().NoError(s.client.GetWorkflow(ctx, workflowID, "").Get(ctx, nil))
	// There was no transaction to cancel.
	s.Empty(s.recorded())
}

func (s *EarlyReturnLocalTestSuite) TestFailedInitializationFailsTheUpdateAndCancels() {
	s.startWorker()
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	workflowID := "tx-go-" + uuid.NewString()
	_, err := s.startTransaction(ctx, earlyreturnlocal.TransactionRequest{Amount: 10, Currency: "XYZ"}, workflowID)
	s.Require().Error(err)
	s.Contains(err.Error(), "no ledger for currency XYZ")
	s.Require().NoError(s.client.GetWorkflow(ctx, workflowID, "").Get(ctx, nil))
	// The validated transaction is cancelled instead of settled.
	s.Equal([]string{"cancel VALIDATED"}, s.recorded())
}
