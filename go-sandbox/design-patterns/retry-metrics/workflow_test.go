package downstream_test

import (
	"sync"
	"testing"
	"time"

	"github.com/stretchr/testify/require"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/testsuite"

	downstream "my-org/quickstart/design-patterns/retry-metrics"
)

// increment is one counter increment and the tags it carried.
type increment struct {
	name string
	tags map[string]string
}

// capturingHandler records counter increments so tests can read what the Activities emit.
type capturingHandler struct {
	mu         *sync.Mutex
	tags       map[string]string
	increments *[]increment
}

func newCapturingHandler() *capturingHandler {
	return &capturingHandler{mu: &sync.Mutex{}, tags: map[string]string{}, increments: &[]increment{}}
}

func (h *capturingHandler) WithTags(tags map[string]string) client.MetricsHandler {
	merged := map[string]string{}
	for k, v := range h.tags {
		merged[k] = v
	}
	for k, v := range tags {
		merged[k] = v
	}
	return &capturingHandler{mu: h.mu, tags: merged, increments: h.increments}
}

type counterFunc func(int64)

func (f counterFunc) Inc(n int64) { f(n) }

type nopGauge struct{}

func (nopGauge) Update(float64) {}

type nopTimer struct{}

func (nopTimer) Record(time.Duration) {}

func (h *capturingHandler) Counter(name string) client.MetricsCounter {
	return counterFunc(func(n int64) {
		h.mu.Lock()
		defer h.mu.Unlock()
		for i := int64(0); i < n; i++ {
			*h.increments = append(*h.increments, increment{name: name, tags: h.tags})
		}
	})
}

func (h *capturingHandler) Gauge(string) client.MetricsGauge { return nopGauge{} }

func (h *capturingHandler) Timer(string) client.MetricsTimer { return nopTimer{} }

// counted returns the increments of the named counter.
func (h *capturingHandler) counted(name string) []increment {
	h.mu.Lock()
	defer h.mu.Unlock()
	var out []increment
	for _, inc := range *h.increments {
		if inc.name == name {
			out = append(out, inc)
		}
	}
	return out
}

func TestCounterIncrementsOnEachAttemptPastTheThreshold(t *testing.T) {
	handler := newCapturingHandler()
	var suite testsuite.WorkflowTestSuite
	suite.SetMetricsHandler(handler)
	env := suite.NewTestWorkflowEnvironment()
	env.RegisterActivity(downstream.CallDownstreamService)
	downstream.SetDownstreamFailures(7) // Attempts 1-7 fail, attempt 8 succeeds

	env.ExecuteWorkflow(downstream.MonitoredRetryWorkflow, "/payments")

	require.NoError(t, env.GetWorkflowError())
	var result string
	require.NoError(t, env.GetWorkflowResult(&result))
	require.Equal(t, "response from /payments", result)
	// Attempts 6, 7, and 8 are past the threshold of 5.
	require.Len(t, handler.counted("high_activity_error_count"), 3)
}

func TestTagsIdentifyTheActivityAndEndpoint(t *testing.T) {
	handler := newCapturingHandler()
	var suite testsuite.WorkflowTestSuite
	suite.SetMetricsHandler(handler)
	env := suite.NewTestWorkflowEnvironment()
	env.RegisterActivity(downstream.CallDownstreamServiceWithTags)
	env.RegisterWorkflow(taggedWorkflow)
	downstream.SetDownstreamFailures(5) // Attempt 6 succeeds and emits one increment

	env.ExecuteWorkflow(taggedWorkflow, "/payments")

	require.NoError(t, env.GetWorkflowError())
	increments := handler.counted("high_activity_error_count")
	require.Len(t, increments, 1)
	require.Equal(t, "CallDownstreamServiceWithTags", increments[0].tags["activity_type"])
	require.Equal(t, "/payments", increments[0].tags["endpoint"])
}
