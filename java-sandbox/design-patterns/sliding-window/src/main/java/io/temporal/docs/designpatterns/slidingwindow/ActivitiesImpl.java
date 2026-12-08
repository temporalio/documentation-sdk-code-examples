package io.temporal.docs.designpatterns.slidingwindow;

public class ActivitiesImpl implements Activities {
  @Override
  public void processRecord(String recordId) {
    System.out.println("Processing " + recordId);
  }
}
