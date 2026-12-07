package io.temporal.docs.designpatterns.approval;

// @@@SNIPSTART java-pattern-approval-multi-level-data
public record MultiLevelApprovalData(
    String level, // "L1", "L2", "L3"
    String approver,
    String decision,
    String comments) {}
// @@@SNIPEND
