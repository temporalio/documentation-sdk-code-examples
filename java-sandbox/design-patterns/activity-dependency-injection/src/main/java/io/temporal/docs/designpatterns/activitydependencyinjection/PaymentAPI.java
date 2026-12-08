package io.temporal.docs.designpatterns.activitydependencyinjection;

/** Charges a customer through an outside payment service. */
public interface PaymentAPI {
    String charge(String orderId, int amount);
}
