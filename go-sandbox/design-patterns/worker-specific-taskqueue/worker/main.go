// @@@SNIPSTART go-pattern-worker-specific-taskqueue-worker
package main

import (
	"fmt"
	"log"
	"os"

	"github.com/google/uuid"
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/worker"

	. "my-org/quickstart/design-patterns/worker-specific-taskqueue"
)

func main() {
	c, err := client.Dial(client.Options{})
	if err != nil {
		log.Fatalln("Unable to create client", err)
	}
	defer c.Close()

	hostName, err := os.Hostname()
	if err != nil {
		log.Fatalln("Unable to get host name", err)
	}
	hostTaskQueue := fmt.Sprintf("FileProcessing-%s-%s", hostName, uuid.New().String())

	activities, err := NewStoreActivities(hostTaskQueue)
	if err != nil {
		log.Fatalln("Unable to create activities", err)
	}
	defaultWorker, hostWorker := createWorkers(c, activities)

	err = defaultWorker.Start()
	if err != nil {
		log.Fatalln("Unable to start default worker", err)
	}
	err = hostWorker.Start()
	if err != nil {
		log.Fatalln("Unable to start host worker", err)
	}

	// Block until interrupted
	<-worker.InterruptCh()
	hostWorker.Stop()
	defaultWorker.Stop()
}

func createWorkers(c client.Client, activities *StoreActivities) (worker.Worker, worker.Worker) {
	defaultWorker := worker.New(c, DefaultTaskQueue, worker.Options{})
	defaultWorker.RegisterWorkflow(FileProcessingWorkflow)
	defaultWorker.RegisterActivity(activities)

	hostWorker := worker.New(c, activities.HostSpecificTaskQueue, worker.Options{})
	hostWorker.RegisterActivity(activities)
	return defaultWorker, hostWorker
}

// @@@SNIPEND
