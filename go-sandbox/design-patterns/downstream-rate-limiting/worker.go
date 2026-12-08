package downstreamratelimiting

// @@@SNIPSTART go-pattern-downstream-rate-limiting-worker
import (
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/worker"
)

// RunRateLimitedWorker runs a dedicated worker for rate-limited activities.
// You will also need a separate worker registered on your workflow task queue.
func RunRateLimitedWorker(c client.Client, interruptCh <-chan interface{}) error {
	w := worker.New(c, "rate-limited-tq", worker.Options{
		TaskQueueActivitiesPerSecond: 5.0,
	})
	w.RegisterActivity(CallApi)
	return w.Run(interruptCh)
}

// @@@SNIPEND
