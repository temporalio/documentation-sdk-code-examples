package eventaccumulator_test

import (
	"context"
	"testing"
	"time"

	"github.com/stretchr/testify/suite"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/testsuite"

	eventaccumulator "my-org/quickstart/design-patterns/event-accumulator"
)

type AccumulatorTestSuite struct {
	suite.Suite
	testsuite.WorkflowTestSuite
}

func TestAccumulatorTestSuite(t *testing.T) {
	suite.Run(t, new(AccumulatorTestSuite))
}

// newEnv records the batch ProcessItems receives and when it runs.
func (s *AccumulatorTestSuite) newEnv() (*testsuite.TestWorkflowEnvironment, *[]eventaccumulator.OrderItem, *time.Duration) {
	env := s.NewTestWorkflowEnvironment()
	start := env.Now()
	var batch []eventaccumulator.OrderItem
	var processedAfter time.Duration
	env.RegisterActivityWithOptions(func(ctx context.Context, bucketKey string, items []eventaccumulator.OrderItem) (string, error) {
		batch = items
		processedAfter = env.Now().Sub(start)
		return eventaccumulator.ProcessItems(ctx, bucketKey, items)
	}, activity.RegisterOptions{Name: "ProcessItems"})
	return env, &batch, &processedAfter
}

func item(orderID, itemID string) eventaccumulator.OrderItem {
	return eventaccumulator.OrderItem{OrderID: orderID, ItemID: itemID}
}

func (s *AccumulatorTestSuite) result(env *testsuite.TestWorkflowEnvironment) string {
	s.True(env.IsWorkflowCompleted())
	s.NoError(env.GetWorkflowError())
	var result string
	s.NoError(env.GetWorkflowResult(&result))
	return result
}

func (s *AccumulatorTestSuite) Test_EachSignalResetsTheInactivityWindowAndDuplicatesAreDropped() {
	env, batch, processedAfter := s.newEnv()
	env.RegisterDelayedCallback(func() { env.SignalWorkflow("add-item", item("order-A", "item-1")) }, 0)
	env.RegisterDelayedCallback(func() { env.SignalWorkflow("add-item", item("order-A", "item-2")) }, 8*time.Second)
	env.RegisterDelayedCallback(func() { env.SignalWorkflow("add-item", item("order-A", "item-1")) }, 16*time.Second)
	env.RegisterDelayedCallback(func() { env.SignalWorkflow("add-item", item("order-B", "item-3")) }, 17*time.Second)
	env.ExecuteWorkflow(eventaccumulator.AccumulatorWorkflow, "order-A", nil, nil)

	s.Equal("Order order-A: 2 items fulfilled", s.result(env))
	s.Equal([]eventaccumulator.OrderItem{item("order-A", "item-1"), item("order-A", "item-2")}, *batch)
	// The last Signal arrived at 17s, so the 10-second window closed at 27s.
	s.Equal(27*time.Second, *processedAfter)
}

func (s *AccumulatorTestSuite) Test_FlushProcessesTheBatchWithoutWaiting() {
	env, batch, processedAfter := s.newEnv()
	env.RegisterDelayedCallback(func() { env.SignalWorkflow("add-item", item("order-A", "item-1")) }, time.Second)
	env.RegisterDelayedCallback(func() { env.SignalWorkflow("flush", nil) }, 2*time.Second)
	env.ExecuteWorkflow(eventaccumulator.AccumulatorWorkflow, "order-A", nil, nil)

	s.Equal("Order order-A: 1 items fulfilled", s.result(env))
	s.Len(*batch, 1)
	s.Equal(2*time.Second, *processedAfter)
}

func (s *AccumulatorTestSuite) Test_StateCarriedFromThePreviousRunStillDeduplicates() {
	env, batch, _ := s.newEnv()
	env.RegisterDelayedCallback(func() { env.SignalWorkflow("add-item", item("order-A", "item-1")) }, time.Second)
	env.RegisterDelayedCallback(func() { env.SignalWorkflow("add-item", item("order-A", "item-2")) }, 2*time.Second)
	env.ExecuteWorkflow(eventaccumulator.AccumulatorWorkflow, "order-A",
		[]eventaccumulator.OrderItem{item("order-A", "item-1")}, []string{"item-1"})

	s.Equal("Order order-A: 2 items fulfilled", s.result(env))
	s.Equal([]eventaccumulator.OrderItem{item("order-A", "item-1"), item("order-A", "item-2")}, *batch)
}
