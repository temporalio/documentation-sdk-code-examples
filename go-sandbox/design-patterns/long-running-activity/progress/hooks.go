// Package progress holds the basic progress tracking example: a long-running
// Activity that heartbeats its position and resumes from it on retry.
package progress

// processLine handles one line. Tests replace it to record the lines processed.
var processLine = func(line string) {}
