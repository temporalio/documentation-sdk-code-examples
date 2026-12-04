package io.temporal.docs.designpatterns.childworkflows;

public record Order(String id, boolean requiresApproval, double amount) {}
