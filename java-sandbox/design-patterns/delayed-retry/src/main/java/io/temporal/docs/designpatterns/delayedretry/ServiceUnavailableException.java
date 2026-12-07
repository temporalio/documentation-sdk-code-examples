package io.temporal.docs.designpatterns.delayedretry;

public class ServiceUnavailableException extends Exception {
  public ServiceUnavailableException(String message) {
    super(message);
  }
}
