package io.temporal.docs.designpatterns.batchiterator;

public final class Shared {
  public static final String TASK_QUEUE = "batch-iterator";
  // Records per Workflow run. Each record adds history events, so the page size
  // bounds the history of every run.
  public static final int PAGE_SIZE = 100;

  private Shared() {}
}
