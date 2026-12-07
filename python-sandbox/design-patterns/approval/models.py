# @@@SNIPSTART python-pattern-approval-data
from dataclasses import dataclass


@dataclass
class ApprovalData:
    approver: str
    decision: str  # "APPROVED", "REJECTED", "ESCALATED"
    comments: str
    timestamp: int
# @@@SNIPEND


# @@@SNIPSTART python-pattern-approval-multi-level-data
@dataclass
class MultiLevelApprovalData:
    level: str  # "L1", "L2", "L3"
    approver: str
    decision: str
    comments: str
# @@@SNIPEND
