package signalwithstart_test

import (
	"context"
	"os/exec"
	"testing"

	"github.com/stretchr/testify/suite"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	signalwithstart "my-org/quickstart/design-patterns/signal-with-start"
)

// AddItem is client code, so these tests run against a real dev server.
type SignalWithStartTestSuite struct {
	suite.Suite
	server *testsuite.DevServer
	client client.Client
	worker worker.Worker
}

func TestSignalWithStartTestSuite(t *testing.T) {
	suite.Run(t, new(SignalWithStartTestSuite))
}

func (s *SignalWithStartTestSuite) SetupSuite() {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	// Use the installed Temporal CLI when there is one, instead of downloading it.
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	s.Require().NoError(err)
	s.server = server
	s.client = server.Client()

	s.worker = worker.New(s.client, "carts", worker.Options{})
	s.worker.RegisterWorkflow(signalwithstart.ShoppingCartWorkflow)
	s.Require().NoError(s.worker.Start())
}

func (s *SignalWithStartTestSuite) TearDownSuite() {
	if s.worker != nil {
		s.worker.Stop()
	}
	if s.server != nil {
		s.NoError(s.server.Stop())
	}
}

func (s *SignalWithStartTestSuite) items(workflowID string) []signalwithstart.CartItem {
	value, err := s.client.QueryWorkflow(context.Background(), workflowID, "", "items")
	s.Require().NoError(err)
	var items []signalwithstart.CartItem
	s.Require().NoError(value.Get(&items))
	return items
}

func (s *SignalWithStartTestSuite) runID(workflowID string) string {
	desc, err := s.client.DescribeWorkflowExecution(context.Background(), workflowID, "")
	s.Require().NoError(err)
	return desc.WorkflowExecutionInfo.Execution.RunId
}

func (s *SignalWithStartTestSuite) Test_FirstItemStartsTheCartAndLaterItemsReuseIt() {
	ctx := context.Background()
	s.Require().NoError(signalwithstart.AddItem(ctx, s.client, "go-1", "item-1", "apple", 2))
	firstRun := s.runID("cart-go-1")

	s.Require().NoError(signalwithstart.AddItem(ctx, s.client, "go-1", "item-2", "pear", 1))

	s.Equal(firstRun, s.runID("cart-go-1"), "the second call signals the running Workflow")
	s.Equal([]signalwithstart.CartItem{{ProductID: "apple", Quantity: 2}, {ProductID: "pear", Quantity: 1}}, s.items("cart-go-1"))
}

func (s *SignalWithStartTestSuite) Test_DuplicateItemIDIsIgnored() {
	ctx := context.Background()
	s.Require().NoError(signalwithstart.AddItem(ctx, s.client, "go-2", "item-1", "apple", 2))
	s.Require().NoError(signalwithstart.AddItem(ctx, s.client, "go-2", "item-1", "apple", 2))

	s.Equal([]signalwithstart.CartItem{{ProductID: "apple", Quantity: 2}}, s.items("cart-go-2"))
}
