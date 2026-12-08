// @@@SNIPSTART java-pattern-activity-dependency-injection-activities
package io.temporal.docs.designpatterns.activitydependencyinjection;

public class PaymentActivitiesImpl implements PaymentActivities {
    private final DBClient dbClient;
    private final EmailClient emailClient;

    public PaymentActivitiesImpl(DBClient dbClient, EmailClient emailClient) {
        this.dbClient = dbClient;
        this.emailClient = emailClient;
    }

    @Override
    public String chargeCustomer(String orderId, int amount) {
        return dbClient.processPayment(orderId, amount);
    }

    @Override
    public void sendReceipt(String email, String receiptId) {
        emailClient.send(email, "Payment Receipt", receiptId);
    }
}
// @@@SNIPEND
