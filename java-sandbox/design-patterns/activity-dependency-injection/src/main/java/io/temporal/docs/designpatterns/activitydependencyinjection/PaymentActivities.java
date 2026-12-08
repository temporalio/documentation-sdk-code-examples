// @@@SNIPSTART java-pattern-activity-dependency-injection-activities-interface
package io.temporal.docs.designpatterns.activitydependencyinjection;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface PaymentActivities {
    String chargeCustomer(String orderId, int amount);

    void sendReceipt(String email, String receiptId);
}
// @@@SNIPEND
