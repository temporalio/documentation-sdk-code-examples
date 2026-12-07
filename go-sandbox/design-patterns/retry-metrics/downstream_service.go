// Package downstream holds the examples for the Retry Alerting via Metrics
// design pattern page on docs.temporal.io.
package downstream

import (
	"fmt"
	"sync"
)

type Response struct {
	Data string
}

// service stands in for the downstream service: it fails a set number of times, then succeeds.
type service struct {
	mu       sync.Mutex
	failures int
	calls    int
}

var downstream = &service{}

// SetDownstreamFailures makes the downstream service fail the next n calls.
func SetDownstreamFailures(n int) {
	downstream.mu.Lock()
	defer downstream.mu.Unlock()
	downstream.failures = n
	downstream.calls = 0
}

func (s *service) Call(endpoint string) (*Response, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.calls++
	if s.calls <= s.failures {
		return nil, fmt.Errorf("%s unavailable", endpoint)
	}
	return &Response{Data: "response from " + endpoint}, nil
}
