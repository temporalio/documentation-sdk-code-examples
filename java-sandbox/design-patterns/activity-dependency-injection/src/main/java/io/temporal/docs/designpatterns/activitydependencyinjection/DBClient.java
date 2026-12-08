package io.temporal.docs.designpatterns.activitydependencyinjection;

/** Stores payments. */
public interface DBClient {
    String processPayment(String orderId, int amount);
}
