package io.temporal.docs.designpatterns.mapreducetree;

public class ActivitiesImpl implements Activities {
  @Override
  public String processLeaf(String record) {
    return "processed-" + record;
  }
}
