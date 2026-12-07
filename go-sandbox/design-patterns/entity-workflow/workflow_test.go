package entityworkflow_test

import (
	"context"
	"fmt"
	"os/exec"
	"testing"
	"time"

	"github.com/stretchr/testify/suite"
	enumspb "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	entityworkflow "my-org/quickstart/design-patterns/entity-workflow"
)

const taskQueue = "entity-workflow"

// Runs against a dev server that suggests Continue-As-New after 30 history
// events, so the tests can watch the entity carry its state into a new run.
type EntityWorkflowTestSuite struct {
	suite.Suite
	server *testsuite.DevServer
	client client.Client
	worker worker.Worker
}

func TestEntityWorkflowTestSuite(t *testing.T) {
	suite.Run(t, new(EntityWorkflowTestSuite))
}

func (s *EntityWorkflowTestSuite) SetupSuite() {
	opts := testsuite.DevServerOptions{
		LogLevel:  "error",
		ExtraArgs: []string{"--dynamic-config-value", "limit.historyCount.suggestContinueAsNew=30"},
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
	s.worker.RegisterWorkflow(entityworkflow.UserAccountWorkflow)
	s.worker.RegisterActivity(entityworkflow.ValidateProfile)
	s.Require().NoError(s.worker.Start())
}

func (s *EntityWorkflowTestSuite) TearDownSuite() {
	if s.worker != nil {
		s.worker.Stop()
	}
	if s.server != nil {
		s.NoError(s.server.Stop())
	}
}

func (s *EntityWorkflowTestSuite) start(userID string) client.WorkflowRun {
	run, err := s.client.ExecuteWorkflow(context.Background(),
		client.StartWorkflowOptions{ID: userID, TaskQueue: taskQueue},
		entityworkflow.UserAccountWorkflow, entityworkflow.UserAccountInput{UserID: userID})
	s.Require().NoError(err)
	return run
}

func (s *EntityWorkflowTestSuite) update(userID, name string, args ...interface{}) error {
	handle, err := s.client.UpdateWorkflow(context.Background(), client.UpdateWorkflowOptions{
		WorkflowID:   userID,
		UpdateName:   name,
		Args:         args,
		WaitForStage: client.WorkflowUpdateStageCompleted,
	})
	if err != nil {
		return err
	}
	return handle.Get(context.Background(), nil)
}

func (s *EntityWorkflowTestSuite) state(userID string) entityworkflow.UserState {
	value, err := s.client.QueryWorkflow(context.Background(), userID, "", "getState")
	s.Require().NoError(err)
	var state entityworkflow.UserState
	s.Require().NoError(value.Get(&state))
	return state
}

func (s *EntityWorkflowTestSuite) Test_UpdatesChangeTheEntityAndDeleteCompletesIt() {
	run := s.start("user-go-1")
	profile := entityworkflow.ProfileData{Name: "Ada", Email: "ada@example.com"}

	s.Require().NoError(s.update("user-go-1", "updateProfile", profile))
	s.Equal(profile, s.state("user-go-1").Profile)

	s.ErrorContains(s.update("user-go-1", "updateProfile", entityworkflow.ProfileData{Name: "Ada", Email: "nope"}), "invalid email address")
	s.Equal(profile, s.state("user-go-1").Profile, "a rejected profile leaves the state unchanged")

	s.Require().NoError(s.update("user-go-1", "suspend"))
	s.Equal("SUSPENDED", s.state("user-go-1").Status)

	s.Require().NoError(s.client.SignalWorkflow(context.Background(), "user-go-1", "", "delete", nil))
	s.NoError(run.Get(context.Background(), nil))
}

func (s *EntityWorkflowTestSuite) Test_ContinueAsNewCarriesStateIntoTheNextRun() {
	first := s.start("user-go-2")
	created := s.state("user-go-2").CreatedAt

	// Each Update adds history events. Keep going until the server suggests Continue-As-New.
	var latest string
	s.Eventually(func() bool {
		latest = fmt.Sprintf("ada-%d@example.com", time.Now().UnixNano())
		s.Require().NoError(s.update("user-go-2", "updateProfile", entityworkflow.ProfileData{Name: "Ada", Email: latest}))
		desc, err := s.client.DescribeWorkflowExecution(context.Background(), "user-go-2", "")
		s.Require().NoError(err)
		return desc.WorkflowExecutionInfo.Execution.RunId != first.GetRunID()
	}, 30*time.Second, 10*time.Millisecond)

	desc, err := s.client.DescribeWorkflowExecution(context.Background(), "user-go-2", first.GetRunID())
	s.Require().NoError(err)
	s.Equal(enumspb.WORKFLOW_EXECUTION_STATUS_CONTINUED_AS_NEW, desc.WorkflowExecutionInfo.Status)

	state := s.state("user-go-2")
	s.Equal(latest, state.Profile.Email)
	s.Equal("ACTIVE", state.Status)
	s.True(created.Equal(state.CreatedAt), "CreatedAt comes from the first run")
}
