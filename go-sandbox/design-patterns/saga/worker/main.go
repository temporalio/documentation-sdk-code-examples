package main

import (
	"log"

	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/worker"

	"my-org/quickstart/design-patterns/saga"
)

func main() {
	opts, err := saga.ClientOptions()
	if err != nil {
		log.Fatalln("Unable to load client options", err)
	}
	c, err := client.Dial(opts)
	if err != nil {
		log.Fatalln("Unable to create client", err)
	}
	defer c.Close()

	w := worker.New(c, saga.TaskQueue, worker.Options{})
	w.RegisterWorkflow(saga.OpenAccount)
	w.RegisterActivity(saga.CreateAccount)
	w.RegisterActivity(saga.AddAddress)
	w.RegisterActivity(saga.AddClient)
	w.RegisterActivity(saga.AddBankAccount)
	w.RegisterActivity(saga.ClearPostalAddresses)
	w.RegisterActivity(saga.RemoveClient)
	w.RegisterActivity(saga.DisconnectBankAccounts)

	if err := w.Run(worker.InterruptCh()); err != nil {
		log.Fatalln("Unable to start Worker", err)
	}
}
