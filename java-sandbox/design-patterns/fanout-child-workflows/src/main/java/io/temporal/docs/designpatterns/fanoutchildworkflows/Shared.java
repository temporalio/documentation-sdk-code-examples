package io.temporal.docs.designpatterns.fanoutchildworkflows;

public final class Shared {
  public static final String TASK_QUEUE = "fanout-child-workflows";
  // Records per child Workflow. Stay well under the 2,000 in-flight Activity limit.
  public static final int CHUNK_SIZE = 500;

  private Shared() {}
}
