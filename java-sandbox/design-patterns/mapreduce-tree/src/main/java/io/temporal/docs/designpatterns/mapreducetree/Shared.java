package io.temporal.docs.designpatterns.mapreducetree;

public final class Shared {
  public static final String TASK_QUEUE = "mapreduce-tree";
  public static final String RESULT_SIGNAL = "nodeResult";
  // A Node with this many records or fewer starts one Leaf per record.
  public static final int LEAF_THRESHOLD = 5;
  // Fail the tree if it grows deeper than this.
  public static final int MAX_DEPTH = 10;

  private Shared() {}
}
