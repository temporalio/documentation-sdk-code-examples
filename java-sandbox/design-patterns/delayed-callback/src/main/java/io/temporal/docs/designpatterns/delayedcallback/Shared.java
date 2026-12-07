package io.temporal.docs.designpatterns.delayedcallback;

public final class Shared {
  public static final String TASK_QUEUE = "delayed-callback";

  public record OrderInput(String orderId, double amount) {}

  /** The body of the inbound payment webhook. */
  public record PaymentPayload(String paymentId, double amount) {}

  public record CallbackInput(String callbackUrl, String data, int delaySeconds) {}

  public record JobInput(String payload) {}

  private Shared() {}
}
