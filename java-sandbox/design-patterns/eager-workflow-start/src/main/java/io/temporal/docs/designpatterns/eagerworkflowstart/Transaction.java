package io.temporal.docs.designpatterns.eagerworkflowstart;

public record Transaction(String id, double amount, String currency, String status) {}
