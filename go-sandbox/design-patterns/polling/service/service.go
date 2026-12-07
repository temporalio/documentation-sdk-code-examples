// Package service is a stand-in for the external service the polling examples
// on docs.temporal.io check. It reports PENDING until a set number of checks,
// then COMPLETED.
package service

import "sync"

// ExternalService counts status checks.
type ExternalService struct {
	mu            sync.Mutex
	calls         int
	completeAfter int
}

// Shared is the instance the polling Activities check.
var Shared = &ExternalService{completeAfter: 3}

// Reset starts counting again and completes on the completeAfter-th check.
func (s *ExternalService) Reset(completeAfter int) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.calls = 0
	s.completeAfter = completeAfter
}

// Calls returns how many times CheckStatus has been called since the last Reset.
func (s *ExternalService) Calls() int {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.calls
}

// CheckStatus returns COMPLETED once enough checks have been made, and PENDING before that.
func (s *ExternalService) CheckStatus() (string, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.calls++
	if s.calls >= s.completeAfter {
		return "COMPLETED", nil
	}
	return "PENDING", nil
}
