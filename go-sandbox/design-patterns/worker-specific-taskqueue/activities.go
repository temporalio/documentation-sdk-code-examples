package workerspecifictaskqueue

// @@@SNIPSTART go-pattern-worker-specific-taskqueue-activities
import (
	"context"
	"os"
	"path/filepath"
	"strings"

	"github.com/google/uuid"
	"go.temporal.io/sdk/temporal"
)

// NewStoreActivities sets the host-specific Task Queue name at Worker startup.
func NewStoreActivities(hostSpecificTaskQueue string) (*StoreActivities, error) {
	dir, err := os.MkdirTemp("", "file-processing-")
	if err != nil {
		return nil, err
	}
	return &StoreActivities{HostSpecificTaskQueue: hostSpecificTaskQueue, LocalDir: dir}, nil
}

func (a *StoreActivities) Download(ctx context.Context, source string) (*TaskQueueFileNamePair, error) {
	data, err := os.ReadFile(source)
	if err != nil {
		return nil, err
	}
	// A unique name, so concurrent Workflows don't overwrite each other's files.
	localFile := filepath.Join(a.LocalDir, uuid.NewString()+"-"+filepath.Base(source))
	if err := os.WriteFile(localFile, data, 0o600); err != nil {
		return nil, err
	}
	return &TaskQueueFileNamePair{
		HostTaskQueue: a.HostSpecificTaskQueue,
		FileName:      localFile,
	}, nil
}

func (a *StoreActivities) Process(ctx context.Context, fileName string) (string, error) {
	data, err := a.readLocal(fileName)
	if err != nil {
		return "", err
	}
	processed := fileName + ".processed"
	return processed, os.WriteFile(processed, []byte(strings.ToUpper(string(data))), 0o600)
}

func (a *StoreActivities) Upload(ctx context.Context, fileName string, destination string) error {
	data, err := a.readLocal(fileName)
	if err != nil {
		return err
	}
	return os.WriteFile(destination, data, 0o600)
}

func (a *StoreActivities) readLocal(fileName string) ([]byte, error) {
	if filepath.Dir(fileName) != a.LocalDir {
		return nil, temporal.NewNonRetryableApplicationError(fileName+" is not on this host", "FileNotOnHost", nil)
	}
	return os.ReadFile(fileName)
}

// @@@SNIPEND
