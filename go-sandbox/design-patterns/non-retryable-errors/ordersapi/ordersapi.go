// Package ordersapi is a stand-in for the orders HTTP API the examples call.
// Order IDs choose the response: "missing" returns 404, "invalid" returns 422,
// "flaky" returns 503 once and then 200, and anything else returns 200.
package ordersapi

import (
	"strings"
	"sync"
)

type Response struct {
	StatusCode     int
	ErrorDetail    string
	ConfirmationID string
}

type OrdersClient struct {
	mu       sync.Mutex
	requests []string
}

// Client is the instance the Activities call.
var Client = &OrdersClient{}

func (c *OrdersClient) Post(path string) (*Response, error) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.requests = append(c.requests, path)
	orderID := strings.Split(path, "/")[2]
	switch {
	case orderID == "missing":
		return &Response{StatusCode: 404}, nil
	case orderID == "invalid":
		return &Response{StatusCode: 422, ErrorDetail: "quantity must be positive"}, nil
	case orderID == "flaky" && c.count(path) == 1:
		return &Response{StatusCode: 503}, nil
	}
	return &Response{StatusCode: 200, ConfirmationID: "conf-" + orderID}, nil
}

func (c *OrdersClient) count(path string) int {
	n := 0
	for _, p := range c.requests {
		if p == path {
			n++
		}
	}
	return n
}

// Requests returns the paths posted since the last Reset.
func (c *OrdersClient) Requests() []string {
	c.mu.Lock()
	defer c.mu.Unlock()
	return append([]string(nil), c.requests...)
}

func (c *OrdersClient) Reset() {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.requests = nil
}
