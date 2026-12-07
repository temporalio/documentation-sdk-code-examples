package io.temporal.docs.designpatterns.polling;

import io.temporal.activity.Activity;

// @@@SNIPSTART java-pattern-polling-frequent-activity
public class FrequentPollingActivityImpl implements PollingActivities {
  private final ExternalService externalService;

  public FrequentPollingActivityImpl(ExternalService externalService) {
    this.externalService = externalService;
  }

  @Override
  public String doPoll() {
    while (true) {
      Activity.getExecutionContext().heartbeat(null);

      String result = externalService.checkStatus();

      if (result.equals("COMPLETED")) {
        return result;
      }

      try {
        Thread.sleep(1000);
      } catch (InterruptedException e) {
        throw Activity.wrap(e);
      }
    }
  }
}
// @@@SNIPEND
