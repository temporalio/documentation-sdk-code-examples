// Package eagerworkflowstart holds the examples for the Eager Workflow Start
// design pattern page on docs.temporal.io.
package eagerworkflowstart

const TaskQueue = "eager-workflow-start"

type TransactionRequest struct {
	Amount   float64
	Currency string
}

type Transaction struct {
	ID       string
	Amount   float64
	Currency string
	Status   string
}
