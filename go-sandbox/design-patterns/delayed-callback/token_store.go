package delayedcallback

import (
	"fmt"
	"sync"
)

// A stand-in for the database where Pattern 3 keeps each job's task token.
var (
	tokensMu sync.Mutex
	tokens   = map[string]string{}
)

func persistTaskToken(jobID, tokenHex string) error {
	tokensMu.Lock()
	defer tokensMu.Unlock()
	tokens[jobID] = tokenHex
	return nil
}

func loadTaskToken(jobID string) (string, error) {
	tokensMu.Lock()
	defer tokensMu.Unlock()
	tokenHex, ok := tokens[jobID]
	if !ok {
		return "", fmt.Errorf("no task token for job %s", jobID)
	}
	return tokenHex, nil
}

// PendingJobs returns the IDs of jobs with a stored task token.
func PendingJobs() []string {
	tokensMu.Lock()
	defer tokensMu.Unlock()
	ids := make([]string, 0, len(tokens))
	for id := range tokens {
		ids = append(ids, id)
	}
	return ids
}
