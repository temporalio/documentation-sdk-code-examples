package io.temporal.docs.designpatterns.polling;

/** Checks the service once and returns its current status. */
public class PeriodicPollingActivityImpl implements PollingActivities {
  private final ExternalService externalService;

  public PeriodicPollingActivityImpl(ExternalService externalService) {
    this.externalService = externalService;
  }

  @Override
  public String doPoll() {
    return externalService.checkStatus();
  }
}
