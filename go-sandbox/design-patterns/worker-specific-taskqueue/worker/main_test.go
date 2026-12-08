package main

import (
	"context"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"slices"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/stretchr/testify/suite"
	enumspb "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	. "my-org/quickstart/design-patterns/worker-specific-taskqueue"
)

// Runs against a dev server so each simulated host has its own connection.
type WorkerSpecificTaskQueueTestSuite struct {
	suite.Suite
	server *testsuite.DevServer
}

func TestWorkerSpecificTaskQueueTestSuite(t *testing.T) {
	suite.Run(t, new(WorkerSpecificTaskQueueTestSuite))
}

func (s *WorkerSpecificTaskQueueTestSuite) SetupSuite() {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	// Use the installed Temporal CLI when there is one, instead of downloading it.
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	s.Require().NoError(err)
	s.server = server
}

func (s *WorkerSpecificTaskQueueTestSuite) TearDownSuite() {
	if s.server != nil {
		s.NoError(s.server.Stop())
	}
}

type host struct {
	activities    *StoreActivities
	defaultWorker worker.Worker
	hostWorker    worker.Worker
}

// newHost creates a host's Workers, each host with its own connection as if it
// ran in its own process.
func (s *WorkerSpecificTaskQueueTestSuite) newHost(name string) host {
	c, err := client.Dial(client.Options{HostPort: s.server.FrontendHostPort()})
	s.Require().NoError(err)
	s.T().Cleanup(c.Close)
	activities, err := NewStoreActivities(fmt.Sprintf("FileProcessing-%s-%s", name, uuid.NewString()))
	s.Require().NoError(err)
	defaultWorker, hostWorker := createWorkers(c, activities)
	return host{activities, defaultWorker, hostWorker}
}

func (s *WorkerSpecificTaskQueueTestSuite) start(w worker.Worker) {
	s.Require().NoError(w.Start())
	s.T().Cleanup(w.Stop)
}

func (s *WorkerSpecificTaskQueueTestSuite) inputFile(text string) (string, string) {
	dir := s.T().TempDir()
	source := filepath.Join(dir, "input.txt")
	s.Require().NoError(os.WriteFile(source, []byte(text), 0o600))
	return source, filepath.Join(dir, "output.txt")
}

// scheduled returns the Activity type and Task Queue of every Activity the Workflow scheduled.
func (s *WorkerSpecificTaskQueueTestSuite) scheduled(c client.Client, workflowID string) [][2]string {
	var out [][2]string
	iter := c.GetWorkflowHistory(context.Background(), workflowID, "", false, enumspb.HISTORY_EVENT_FILTER_TYPE_ALL_EVENT)
	for iter.HasNext() {
		event, err := iter.Next()
		s.Require().NoError(err)
		if attrs := event.GetActivityTaskScheduledEventAttributes(); attrs != nil {
			out = append(out, [2]string{attrs.ActivityType.Name, attrs.TaskQueue.Name})
		}
	}
	return out
}

func (s *WorkerSpecificTaskQueueTestSuite) startWorkflow(c client.Client, source, destination string) client.WorkflowRun {
	run, err := c.ExecuteWorkflow(context.Background(), client.StartWorkflowOptions{
		ID:        "file-processing-go-" + uuid.NewString(),
		TaskQueue: DefaultTaskQueue,
	}, FileProcessingWorkflow, source, destination)
	s.Require().NoError(err)
	return run
}

func (s *WorkerSpecificTaskQueueTestSuite) TestProcessesAndUploadsOnTheHostThatDownloaded() {
	hostQueues := []string{}
	for _, name := range []string{"host1", "host2"} {
		h := s.newHost(name)
		hostQueues = append(hostQueues, h.activities.HostSpecificTaskQueue)
		s.start(h.defaultWorker)
		s.start(h.hostWorker)
	}
	c := s.server.Client()
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()

	var runs []client.WorkflowRun
	var destinations []string
	for i := 0; i < 4; i++ {
		source, destination := s.inputFile(fmt.Sprintf("file %d", i))
		runs = append(runs, s.startWorkflow(c, source, destination))
		destinations = append(destinations, destination)
	}
	for i, run := range runs {
		s.Require().NoError(run.Get(ctx, nil))
		data, err := os.ReadFile(destinations[i])
		s.Require().NoError(err)
		s.Equal(fmt.Sprintf("FILE %d", i), string(data))

		// Download ran on the shared queue; process and upload ran on one host's queue.
		scheduled := s.scheduled(c, run.GetID())
		s.Require().Len(scheduled, 3)
		s.Equal([2]string{"Download", DefaultTaskQueue}, scheduled[0])
		s.Equal("Process", scheduled[1][0])
		s.Equal("Upload", scheduled[2][0])
		s.Equal(scheduled[1][1], scheduled[2][1])
		s.Contains(hostQueues, scheduled[1][1])
	}
}

func (s *WorkerSpecificTaskQueueTestSuite) TestRetriesTheSequenceOnAnotherHostWhenTheHostIsGone() {
	lost := s.newHost("lost")
	healthy := s.newHost("healthy")
	c := s.server.Client()
	source, destination := s.inputFile("survives a lost host")

	// Only the lost host polls the shared queue, so it downloads the file.
	s.Require().NoError(lost.defaultWorker.Start())
	run := s.startWorkflow(c, source, destination)
	processOnLost := [2]string{"Process", lost.activities.HostSpecificTaskQueue}
	s.Eventually(func() bool {
		return slices.Contains(s.scheduled(c, run.GetID()), processOnLost)
	}, 10*time.Second, 100*time.Millisecond)
	lost.defaultWorker.Stop()

	// The lost host's host-specific Worker never runs, so process times out after
	// the 10-second Schedule-to-Start timeout and the Workflow starts over.
	s.start(healthy.defaultWorker)
	s.start(healthy.hostWorker)
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	s.Require().NoError(run.Get(ctx, nil))

	data, err := os.ReadFile(destination)
	s.Require().NoError(err)
	s.Equal("SURVIVES A LOST HOST", string(data))
	s.Equal([][2]string{
		{"Download", DefaultTaskQueue},
		processOnLost,
		{"Download", DefaultTaskQueue},
		{"Process", healthy.activities.HostSpecificTaskQueue},
		{"Upload", healthy.activities.HostSpecificTaskQueue},
	}, s.scheduled(c, run.GetID()))
}
