package io.temporal.docs.designpatterns.longrunningactivity;

public record BatchResult(int processedCount, int failedCount) {}
