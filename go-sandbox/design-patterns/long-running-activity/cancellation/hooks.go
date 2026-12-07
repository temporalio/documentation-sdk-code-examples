// Package cancellation holds the example that cleans up when the Activity is
// cancelled.
package cancellation

// processLine handles one line. Tests replace it to record the lines processed.
var processLine = func(line string) {}

// cleanupResources releases whatever the Activity holds. Tests replace it to
// check that it runs on cancellation.
var cleanupResources = func() {}
