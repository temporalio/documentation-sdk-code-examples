package io.temporal.docs.designpatterns.polling;

// @@@SNIPSTART java-pattern-polling-infrequent-activity
public class InfrequentPollingActivityImpl implements PollingActivities {
  private final ExternalService externalService;

  public InfrequentPollingActivityImpl(ExternalService externalService) {
    this.externalService = externalService;
  }

  @Override
  public String doPoll() {
    String result = externalService.checkStatus();

    if (!result.equals("COMPLETED")) {
      throw new RuntimeException("Service not ready, will retry");
    }

    return result;
  }
}
// @@@SNIPEND
