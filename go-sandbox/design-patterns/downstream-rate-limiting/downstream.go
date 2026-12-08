package downstreamratelimiting

import (
	"sync"
	"time"
)

// DownstreamApi stands in for a downstream service with a requests-per-second limit.
type DownstreamApi struct {
	mu           sync.Mutex
	requestTimes []time.Time
}

// Call records when the request arrived and responds.
func (d *DownstreamApi) Call(input string) (string, error) {
	d.mu.Lock()
	defer d.mu.Unlock()
	d.requestTimes = append(d.requestTimes, time.Now())
	return "response to " + input, nil
}

// RequestTimes returns when each request arrived.
func (d *DownstreamApi) RequestTimes() []time.Time {
	d.mu.Lock()
	defer d.mu.Unlock()
	return append([]time.Time(nil), d.requestTimes...)
}

// Reset forgets the recorded requests.
func (d *DownstreamApi) Reset() {
	d.mu.Lock()
	defer d.mu.Unlock()
	d.requestTimes = nil
}

var downstreamApi = &DownstreamApi{}
