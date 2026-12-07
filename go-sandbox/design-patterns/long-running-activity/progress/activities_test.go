package progress

import (
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"github.com/stretchr/testify/require"
	"go.temporal.io/sdk/activity"
	"go.temporal.io/sdk/converter"
	"go.temporal.io/sdk/testsuite"
)

// writeFile writes a file with n numbered lines and returns its path.
func writeFile(t *testing.T, n int) string {
	lines := make([]string, n)
	for i := range lines {
		lines[i] = fmt.Sprintf("line-%d", i)
	}
	path := filepath.Join(t.TempDir(), "data.txt")
	require.NoError(t, os.WriteFile(path, []byte(strings.Join(lines, "\n")+"\n"), 0o600))
	return path
}

// run executes the Activity and returns the lines it processed and the heartbeats it sent.
func run(t *testing.T, path string, details any) ([]string, []int) {
	var processed []string
	processLine = func(line string) { processed = append(processed, line) }
	t.Cleanup(func() { processLine = func(string) {} })

	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestActivityEnvironment()
	env.RegisterActivity(ProcessLargeFile)
	if details != nil {
		env.SetHeartbeatDetails(details)
	}
	var heartbeats []int
	env.SetOnActivityHeartbeatListener(func(_ *activity.Info, d converter.EncodedValues) {
		var line int
		require.NoError(t, d.Get(&line))
		heartbeats = append(heartbeats, line)
	})
	_, err := env.ExecuteActivity(ProcessLargeFile, path)
	require.NoError(t, err)
	return processed, heartbeats
}

func TestHeartbeatsEveryHundredLines(t *testing.T) {
	processed, heartbeats := run(t, writeFile(t, 250), nil)

	require.Len(t, processed, 250)
	// Heartbeats are throttled, so only the first one is guaranteed to be recorded.
	require.Equal(t, 100, heartbeats[0])
}

func TestResumesFromTheLastHeartbeat(t *testing.T) {
	processed, _ := run(t, writeFile(t, 250), 200)

	require.Len(t, processed, 50)
	require.Equal(t, "line-200", processed[0])
}
