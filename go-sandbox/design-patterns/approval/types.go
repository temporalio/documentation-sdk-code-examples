// Package approval holds the examples for the Approval design pattern page on
// docs.temporal.io.
package approval

// @@@SNIPSTART go-pattern-approval-data
type ApprovalData struct {
	Approver  string
	Decision  string // "APPROVED", "REJECTED", "ESCALATED"
	Comments  string
	Timestamp int64
}

// @@@SNIPEND

// @@@SNIPSTART go-pattern-approval-multi-level-data
type MultiLevelApprovalData struct {
	Level    string // "L1", "L2", "L3"
	Approver string
	Decision string
	Comments string
}

// @@@SNIPEND
