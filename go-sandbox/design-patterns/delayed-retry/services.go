// Package delayedretry holds the examples for the Delayed Retry design pattern
// page on docs.temporal.io.
package delayedretry

import (
	"errors"
	"net/http"
	"strings"
	"sync"
)

// Response is what the stand-in HTTP client returns.
type Response struct {
	StatusCode int
	Header     http.Header
	Body       string
}

// apiClient stands in for an HTTP client. An endpoint ending in
// "/rate-limited/<seconds>" returns 429 with that Retry-After on its first call,
// "/rate-limited" returns 429 without the header on its first call, and every
// other call returns 200.
type apiClient struct {
	mu    sync.Mutex
	calls map[string]int
}

var httpClient = &apiClient{calls: map[string]int{}}

func (c *apiClient) Get(endpoint string) (*Response, error) {
	c.mu.Lock()
	c.calls[endpoint]++
	first := c.calls[endpoint] == 1
	c.mu.Unlock()

	parts := strings.Split(strings.TrimSuffix(endpoint, "/"), "/")
	for i, part := range parts {
		if part == "rate-limited" && first {
			header := http.Header{}
			if i+1 < len(parts) {
				header.Set("Retry-After", parts[i+1])
			}
			return &Response{StatusCode: 429, Header: header}, nil
		}
	}
	return &Response{StatusCode: 200, Body: "response from " + endpoint}, nil
}

// ErrServiceUnavailable is what the stand-in downstream service fails with.
var ErrServiceUnavailable = errors.New("service unavailable")

type service struct {
	mu       sync.Mutex
	failures int
	calls    int
}

var downstreamService = &service{}

// SetDownstreamFailures makes the downstream service fail the next n calls.
func SetDownstreamFailures(n int) {
	downstreamService.mu.Lock()
	defer downstreamService.mu.Unlock()
	downstreamService.failures = n
	downstreamService.calls = 0
}

func (s *service) Call(input string) (string, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.calls++
	if s.calls <= s.failures {
		return "", ErrServiceUnavailable
	}
	return "processed " + input, nil
}
