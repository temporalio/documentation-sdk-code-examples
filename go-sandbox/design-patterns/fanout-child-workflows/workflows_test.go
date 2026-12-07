package fanout_test

import (
	"context"
	"sort"
	"sync"
	"testing"

	"github.com/stretchr/testify/require"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/converter"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/workflow"

	fanout "my-org/quickstart/design-patterns/fanout-child-workflows"
)

func TestSplitsTheRecordsIntoChunksOneChildPerChunk(t *testing.T) {
	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestWorkflowEnvironment()
	env.RegisterWorkflow(fanout.RecordBatchWorkflow)

	var mu sync.Mutex
	var processed []int
	env.RegisterActivityWithOptions(func(ctx context.Context, index int) error {
		mu.Lock()
		defer mu.Unlock()
		processed = append(processed, index)
		return nil
	}, activity.RegisterOptions{Name: "ProcessRecord"})

	var childIDs []string
	env.SetOnChildWorkflowStartedListener(func(info *workflow.Info, _ workflow.Context, _ converter.EncodedValues) {
		childIDs = append(childIDs, info.WorkflowExecution.ID)
	})
	env.SetStartWorkflowOptions(client.StartWorkflowOptions{ID: "fanout-go"})

	env.ExecuteWorkflow(fanout.FanOutWorkflow, 25, 10)

	require.NoError(t, env.GetWorkflowError())
	var total int
	require.NoError(t, env.GetWorkflowResult(&total))
	require.Equal(t, 25, total)
	// One child per chunk, each with a Workflow ID derived from the parent's and its offset.
	sort.Strings(childIDs)
	require.Equal(t, []string{"fanout-go/batch-0", "fanout-go/batch-10", "fanout-go/batch-20"}, childIDs)
	// Every record was processed exactly once.
	sort.Ints(processed)
	expected := make([]int, 25)
	for i := range expected {
		expected[i] = i
	}
	require.Equal(t, expected, processed)
}
