// Package earlyreturnlocal holds the examples for the Early Return with Local
// Activities design pattern page on docs.temporal.io.
package earlyreturnlocal

const TaskQueue = "early-return-local-activities"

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
