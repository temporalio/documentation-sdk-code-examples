// Package localactivities holds the examples for the Local Activities design
// pattern page on docs.temporal.io.
package localactivities

const TaskQueue = "local-activities"

type TransactionRequest struct {
	ID     string
	Amount int
}

type Transaction struct {
	ID     string
	Amount int
	Status string
}
