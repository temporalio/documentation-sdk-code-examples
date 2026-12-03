package io.temporal.docs.designpatterns.saga;

public record OpenAccountRequest(
    String accountId, String address, String clientEmail, String bankAccountId) {}
