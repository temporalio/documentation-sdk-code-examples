package io.temporal.docs.designpatterns.approval;

// @@@SNIPSTART java-pattern-approval-data
public record ApprovalData(
    String approver,
    String decision, // "APPROVED", "REJECTED", "ESCALATED"
    String comments,
    long timestamp) {}
// @@@SNIPEND
