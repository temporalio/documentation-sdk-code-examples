package io.temporal.docs.designpatterns.mapreducetree;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface Activities {
  /** Processes one record and returns its result. */
  String processLeaf(String record);
}
