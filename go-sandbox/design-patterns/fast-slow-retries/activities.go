// Package downstream holds the examples for the Fast/Slow Retries design
// pattern page on docs.temporal.io.
package downstream

import "context"

// CallDownstream calls a downstream system that sometimes has brief errors and
// sometimes long outages.
func CallDownstream(ctx context.Context, request string) (string, error) {
	return "Handled " + request, nil
}
