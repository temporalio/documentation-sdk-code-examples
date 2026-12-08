package mapreducetree_test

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
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/temporal"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/worker"

	mapreducetree "my-org/quickstart/design-patterns/mapreduce-tree"
)

// Runs against a dev server so Leaves and Nodes signal real parents.
type MapReduceTreeTestSuite struct {
	suite.Suite
	server *testsuite.DevServer
	client client.Client
	worker worker.Worker
}

func TestMapReduceTreeTestSuite(t *testing.T) {
	suite.Run(t, new(MapReduceTreeTestSuite))
}

func (s *MapReduceTreeTestSuite) SetupSuite() {
	opts := testsuite.DevServerOptions{LogLevel: "error"}
	// Use the installed Temporal CLI when there is one, instead of downloading it.
	if path, err := exec.LookPath("temporal"); err == nil {
		opts.ExistingPath = path
	}
	server, err := testsuite.StartDevServer(context.Background(), opts)
	s.Require().NoError(err)
	s.server = server
	s.client = server.Client()

	s.worker = worker.New(s.client, mapreducetree.TaskQueue, worker.Options{})
	s.worker.RegisterWorkflow(mapreducetree.NodeWorkflow)
	s.worker.RegisterWorkflow(mapreducetree.LeafWorkflow)
	s.worker.RegisterActivity(mapreducetree.ProcessLeaf)
	s.Require().NoError(s.worker.Start())
}

func (s *MapReduceTreeTestSuite) TearDownSuite() {
	if s.worker != nil {
		s.worker.Stop()
	}
	if s.server != nil {
		s.NoError(s.server.Stop())
	}
}

func (s *MapReduceTreeTestSuite) TestSplitsRecordsIntoATreeAndAggregatesEveryLeafResult() {
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	records := make([]string, 20)
	expected := make([]string, 20)
	for i := range records {
		records[i] = fmt.Sprintf("r%d", i)
		expected[i] = "processed-" + records[i]
	}
	rootID := "mapreduce-go-" + uuid.NewString()
	run, err := s.client.ExecuteWorkflow(ctx, client.StartWorkflowOptions{
		ID:        rootID,
		TaskQueue: mapreducetree.TaskQueue,
	}, mapreducetree.NodeWorkflow, records, 0, "")
	s.Require().NoError(err)
	var results []string
	s.Require().NoError(run.Get(ctx, &results))

	// Every record's result reached the Root, once.
	sort.Strings(results)
	sort.Strings(expected)
	s.Equal(expected, results)

	// 20 records split into two Nodes of 10, each split again into two of 5. Those
	// are at the threshold, so each starts one Leaf per record. Every child completed.
	var tree []string
	for i := 0; i < 2; i++ {
		tree = append(tree, fmt.Sprintf("%s/node-d1-%d", rootID, i))
		for j := 0; j < 2; j++ {
			node := fmt.Sprintf("%s/node-d1-%d/node-d2-%d", rootID, i, j)
			tree = append(tree, node)
			for n := i*10 + j*5; n < i*10+j*5+5; n++ {
				tree = append(tree, fmt.Sprintf("%s/leaf-r%d", node, n))
			}
		}
	}
	s.Len(tree, 26)
	for _, id := range tree {
		desc, err := s.client.DescribeWorkflowExecution(ctx, id, "")
		s.Require().NoError(err)
		// A child finishes after its Signal reaches the parent, so it can still be running here.
		if desc.WorkflowExecutionInfo.Status == enumspb.WORKFLOW_EXECUTION_STATUS_RUNNING {
			s.Require().NoError(s.client.GetWorkflow(ctx, id, "").Get(ctx, nil))
			desc, err = s.client.DescribeWorkflowExecution(ctx, id, "")
			s.Require().NoError(err)
		}
		s.Equal(enumspb.WORKFLOW_EXECUTION_STATUS_COMPLETED, desc.WorkflowExecutionInfo.Status, id)
	}
}

func (s *MapReduceTreeTestSuite) TestFailsTheWorkflowWhenTheTreeIsTooDeep() {
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	run, err := s.client.ExecuteWorkflow(ctx, client.StartWorkflowOptions{
		ID:                       "mapreduce-go-" + uuid.NewString(),
		TaskQueue:                mapreducetree.TaskQueue,
		WorkflowExecutionTimeout: 10 * time.Second,
	}, mapreducetree.NodeWorkflow, []string{"r0"}, mapreducetree.MaxDepth+1, "")
	s.Require().NoError(err)

	err = run.Get(ctx, nil)
	var appErr *temporal.ApplicationError
	s.Require().ErrorAs(err, &appErr)
	s.Equal(fmt.Sprintf("tree depth exceeded %d", mapreducetree.MaxDepth), appErr.Error())
}
