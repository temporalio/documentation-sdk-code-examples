// @@@SNIPSTART java-pattern-activity-dependency-injection-breaker-activities
package io.temporal.docs.designpatterns.activitydependencyinjection.circuitbreaker;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.temporal.docs.designpatterns.activitydependencyinjection.EmailClient;
import io.temporal.docs.designpatterns.activitydependencyinjection.PaymentAPI;
import io.temporal.docs.designpatterns.activitydependencyinjection.PaymentActivities;

public class PaymentActivitiesImpl implements PaymentActivities {
    private final PaymentAPI paymentApi;
    private final EmailClient emailClient;
    private final CircuitBreaker breaker;

    public PaymentActivitiesImpl(PaymentAPI paymentApi, EmailClient emailClient, CircuitBreaker breaker) {
        this.paymentApi = paymentApi;
        this.emailClient = emailClient;
        this.breaker = breaker;
    }

    @Override
    public String chargeCustomer(String orderId, int amount) {
        // Throws CallNotPermittedException when the breaker is open.
        return breaker.executeSupplier(() -> paymentApi.charge(orderId, amount));
    }

    @Override
    public void sendReceipt(String email, String receiptId) {
        emailClient.send(email, "Payment Receipt", receiptId);
    }
}
// @@@SNIPEND
