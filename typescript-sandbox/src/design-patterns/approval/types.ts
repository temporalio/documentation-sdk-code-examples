// @@@SNIPSTART typescript-pattern-approval-data
export interface ApprovalData {
  approver: string;
  decision: 'APPROVED' | 'REJECTED' | 'ESCALATED';
  comments: string;
  timestamp: number;
}
// @@@SNIPEND

// @@@SNIPSTART typescript-pattern-approval-multi-level-data
export interface MultiLevelApprovalData {
  level: 'L1' | 'L2' | 'L3';
  approver: string;
  decision: string;
  comments: string;
}
// @@@SNIPEND
