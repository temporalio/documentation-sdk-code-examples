package requestresponse_test

import (
	"context"
	"fmt"
	"os/exec"
	"testing"

	"github.com/stretchr/testify/suite"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	requestresponse "my-org/quickstart/design-patterns/request-response-via-updates"
)

const taskQueue = "request-response-via-updates"

// Runs against a real dev server so Updates go through the client, validator, and history.
type RequestResponseTestSuite struct {
	suite.Suite
	server *testsuite.DevServer
	client client.Client
	worker worker.Worker
}

func TestRequestResponseTestSuite(t *testing.T) {
	suite.Run(t, new(RequestResponseTestSuite))
}

func (s *RequestResponseTestSuite) SetupSuite() {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	// Use the installed Temporal CLI when there is one, instead of downloading it.
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	s.Require().NoError(err)
	s.server = server
	s.client = server.Client()

	s.worker = worker.New(s.client, taskQueue, worker.Options{})
	s.worker.RegisterWorkflow(requestresponse.TaskWorkflow)
	s.Require().NoError(s.worker.Start())
}

func (s *RequestResponseTestSuite) TearDownSuite() {
	if s.worker != nil {
		s.worker.Stop()
	}
	if s.server != nil {
		s.NoError(s.server.Stop())
	}
}

func (s *RequestResponseTestSuite) start(id string) {
	_, err := s.client.ExecuteWorkflow(context.Background(), client.StartWorkflowOptions{ID: id, TaskQueue: taskQueue}, requestresponse.TaskWorkflow)
	s.Require().NoError(err)
}

func (s *RequestResponseTestSuite) assign(id, taskName string) (requestresponse.AssignmentResult, error) {
	handle, err := s.client.UpdateWorkflow(context.Background(), client.UpdateWorkflowOptions{
		WorkflowID:   id,
		UpdateName:   "AssignTask",
		Args:         []interface{}{taskName},
		WaitForStage: client.WorkflowUpdateStageCompleted,
	})
	var result requestresponse.AssignmentResult
	if err != nil {
		return result, err
	}
	err = handle.Get(context.Background(), &result)
	return result, err
}

func (s *RequestResponseTestSuite) tasks(id string) []string {
	value, err := s.client.QueryWorkflow(context.Background(), id, "", "GetTasks")
	s.Require().NoError(err)
	var tasks []string
	s.Require().NoError(value.Get(&tasks))
	return tasks
}

func (s *RequestResponseTestSuite) Test_AssignTaskReturnsATypedResult() {
	s.start("tasks-go-1")

	first, err := s.assign("tasks-go-1", "review")
	s.Require().NoError(err)
	second, err := s.assign("tasks-go-1", "deploy")
	s.Require().NoError(err)

	s.Equal("review", first.TaskName)
	s.Equal(1, first.TotalTasks)
	s.Equal(2, second.TotalTasks)
	s.NotEmpty(first.AssignmentID)
	s.NotEqual(first.AssignmentID, second.AssignmentID)
	s.Equal([]string{"review", "deploy"}, s.tasks("tasks-go-1"))
}

func (s *RequestResponseTestSuite) Test_ValidatorRejectsTasksPastTheLimit() {
	s.start("tasks-go-2")
	for i := 0; i < requestresponse.MaxTasks; i++ {
		_, err := s.assign("tasks-go-2", fmt.Sprintf("task-%d", i))
		s.Require().NoError(err)
	}

	_, err := s.assign("tasks-go-2", "one-too-many")

	s.ErrorContains(err, "task limit reached")
	s.Len(s.tasks("tasks-go-2"), requestresponse.MaxTasks)
}
