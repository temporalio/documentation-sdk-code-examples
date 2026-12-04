package io.temporal.docs.designpatterns.parallelexecution;

import java.util.List;

public record ProcessingReport(List<Result> results) {}
