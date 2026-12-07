package batchiterator_test

import (
	"context"
	"fmt"
	"testing"

	"github.com/stretchr/testify/require"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/converter"
	"go.temporal.io/sdk/testsuite"
	"go.temporal.io/sdk/workflow"

	batchiterator "my-org/quickstart/design-patterns/batch-iterator"
)

type fakeDataSource struct {
	records        []batchiterator.Record
	fetchedOffsets []int
	processed      []string
}

func newFakeDataSource(count int) *fakeDataSource {
	s := &fakeDataSource{}
	for i := 0; i < count; i++ {
		s.records = append(s.records, batchiterator.Record{ID: fmt.Sprintf("record-%d", i)})
	}
	return s
}

func ids(count int) []string {
	out := make([]string, count)
	for i := range out {
		out[i] = fmt.Sprintf("record-%d", i)
	}
	return out
}

// runBatch runs the Workflow and follows its Continue-As-New chain, starting each
// run with the arguments the previous run passed on.
func runBatch(t *testing.T, source *fakeDataSource) (total int, runs int) {
	var suite testsuite.WorkflowTestSuite
	args := []interface{}{0, 0}
	for {
		runs++
		env := suite.NewTestWorkflowEnvironment()
		env.RegisterWorkflow(batchiterator.BatchIteratorWorkflow)
		env.RegisterActivityWithOptions(func(ctx context.Context, offset, limit int) ([]batchiterator.Record, error) {
			source.fetchedOffsets = append(source.fetchedOffsets, offset)
			end := min(offset+limit, len(source.records))
			if offset >= end {
				return []batchiterator.Record{}, nil
			}
			return source.records[offset:end], nil
		}, activity.RegisterOptions{Name: "FetchPage"})
		env.RegisterActivityWithOptions(func(ctx context.Context, record batchiterator.Record) error {
			source.processed = append(source.processed, record.ID)
			return nil
		}, activity.RegisterOptions{Name: "ProcessRecord"})

		env.ExecuteWorkflow(batchiterator.BatchIteratorWorkflow, args...)
		require.True(t, env.IsWorkflowCompleted())

		var can *workflow.ContinueAsNewError
		if err := env.GetWorkflowError(); err != nil {
			require.ErrorAs(t, err, &can)
			var offset, processed int
			require.NoError(t, converter.GetDefaultDataConverter().FromPayloads(can.Input, &offset, &processed))
			args = []interface{}{offset, processed}
			continue
		}
		require.NoError(t, env.GetWorkflowResult(&total))
		return total, runs
	}
}

func TestProcessesOnePagePerRunUntilAShortPage(t *testing.T) {
	source := newFakeDataSource(250)
	total, runs := runBatch(t, source)

	require.Equal(t, 250, total)
	require.Equal(t, 3, runs)
	// Each run fetched one page, at the offset the previous run passed to Continue-As-New.
	require.Equal(t, []int{0, 100, 200}, source.fetchedOffsets)
	// Every record was processed exactly once, in order.
	require.Equal(t, ids(250), source.processed)
}

func TestStopsOnAnEmptyPageWhenTheCountIsAMultipleOfThePageSize(t *testing.T) {
	source := newFakeDataSource(200)
	total, runs := runBatch(t, source)

	require.Equal(t, 200, total)
	// The third run fetched an empty page and returned instead of continuing.
	require.Equal(t, 3, runs)
	require.Equal(t, []int{0, 100, 200}, source.fetchedOffsets)
	require.Equal(t, ids(200), source.processed)
}
