package downstreamratelimiting

import (
	"context"
	"fmt"
	"os/exec"
	"sort"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/stretchr/testify/suite"
	enumspb "go.temporal.io/api/enums/v1"
	taskqueuepb "go.temporal.io/api/taskqueue/v1"
	"go.temporal.io/api/workflowservice/v1"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"
)

const (
	requests = 20
	// With an initial burst of up to one second's worth, 20 requests span about 3 seconds
	// at 5 per second or 1 second at 10 per second. The 2-second bound separates those
	// rates with headroom for dispatch timing. With 15 requests the expected span sat on
	// the 2-second bound, and CI measured 1.8 seconds with the correct cap.
	minSpan = 2 * time.Second
)

// Runs against a dev server, which enforces the Task Queue rate limit.
type RateLimitingTestSuite struct {
	suite.Suite
	server *testsuite.DevServer
	client client.Client
}

func TestRateLimitingTestSuite(t *testing.T) {
	suite.Run(t, new(RateLimitingTestSuite))
}

func (s *RateLimitingTestSuite) SetupSuite() {
	opts := testsuite.DevServerOptions{
		LogLevel: "error",
		// One partition per Task Queue. DescribeTaskQueue lists only the root partition's
		// pollers, and with several partitions a Worker polling another partition can stay
		// unlisted for close to a minute, so the wait for every Worker to poll would time out.
		ExtraArgs: []string{
			"--dynamic-config-value", "matching.numTaskqueueReadPartitions=1",
			"--dynamic-config-value", "matching.numTaskqueueWritePartitions=1",
		},
	}
	// Use the installed Temporal CLI when there is one, instead of downloading it.
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	s.Require().NoError(err)
	s.server = server
	s.client = server.Client()
}

func (s *RateLimitingTestSuite) TearDownSuite() {
	if s.server != nil {
		s.NoError(s.server.Stop())
	}
}

// runRequests runs the requests at once and returns the time from the first
// downstream request to the last.
func (s *RateLimitingTestSuite) runRequests() time.Duration {
	downstreamApi.Reset()
	w := worker.New(s.client, WorkflowTaskQueue, worker.Options{})
	w.RegisterWorkflow(MyWorkflow)
	s.Require().NoError(w.Start())
	defer w.Stop()

	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	var runs []client.WorkflowRun
	for i := 0; i < requests; i++ {
		run, err := s.client.ExecuteWorkflow(ctx, client.StartWorkflowOptions{
			ID:        "rate-limited-go-" + uuid.NewString(),
			TaskQueue: WorkflowTaskQueue,
		}, MyWorkflow, fmt.Sprintf("request-%d", i))
		s.Require().NoError(err)
		runs = append(runs, run)
	}
	var results, expected []string
	for i, run := range runs {
		var result string
		s.Require().NoError(run.Get(ctx, &result))
		results = append(results, result)
		expected = append(expected, fmt.Sprintf("response to request-%d", i))
	}
	sort.Strings(results)
	sort.Strings(expected)
	s.Equal(expected, results)

	times := downstreamApi.RequestTimes()
	s.Require().Len(times, requests)
	return times[len(times)-1].Sub(times[0])
}

// startRateLimitedWorkers runs count rate-limited Workers, each with its own
// connection as if it ran in its own process, until the test ends.
func (s *RateLimitingTestSuite) startRateLimitedWorkers(count int) {
	var identities []string
	for i := 0; i < count; i++ {
		identity := fmt.Sprintf("rate-limited-worker-%d", i)
		identities = append(identities, identity)
		c, err := client.Dial(client.Options{HostPort: s.server.FrontendHostPort(), Identity: identity})
		s.Require().NoError(err)
		stop := make(chan interface{})
		done := make(chan error, 1)
		go func() { done <- RunRateLimitedWorker(c, stop) }()
		s.T().Cleanup(func() {
			close(stop)
			s.NoError(<-done)
			c.Close()
		})
	}

	// Every Worker polls the rate-limited queue.
	s.Eventually(func() bool {
		resp, err := s.client.WorkflowService().DescribeTaskQueue(context.Background(), &workflowservice.DescribeTaskQueueRequest{
			Namespace:     "default",
			TaskQueue:     &taskqueuepb.TaskQueue{Name: RateLimitedTaskQueue},
			TaskQueueType: enumspb.TASK_QUEUE_TYPE_ACTIVITY,
		})
		if err != nil {
			return false
		}
		polling := map[string]bool{}
		for _, p := range resp.Pollers {
			polling[p.Identity] = true
		}
		for _, id := range identities {
			if !polling[id] {
				return false
			}
		}
		return true
	}, 5*time.Second, 100*time.Millisecond)
}

func (s *RateLimitingTestSuite) Test1WithoutACapTheRequestsArriveAtOnce() {
	// Same Activity on a Worker with no throughput cap, for comparison.
	w := worker.New(s.client, RateLimitedTaskQueue, worker.Options{})
	w.RegisterActivity(CallApi)
	s.Require().NoError(w.Start())
	defer w.Stop()
	s.Less(s.runRequests(), time.Second)
}

func (s *RateLimitingTestSuite) Test2TheWorkerCapsTheDownstreamRequestRate() {
	s.startRateLimitedWorkers(1)
	s.GreaterOrEqual(s.runRequests(), minSpan)
}

func (s *RateLimitingTestSuite) Test3TwoWorkersShareOneLimitForTheTaskQueue() {
	// Each Worker sets 5 per second. The limit applies to the Task Queue, so together
	// they still dispatch 5 per second, not 10.
	s.startRateLimitedWorkers(2)
	s.GreaterOrEqual(s.runRequests(), minSpan)
}
