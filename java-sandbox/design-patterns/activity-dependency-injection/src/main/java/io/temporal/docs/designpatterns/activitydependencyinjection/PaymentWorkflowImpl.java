// @@@SNIPSTART java-pattern-activity-dependency-injection-workflow
package io.temporal.docs.designpatterns.activitydependencyinjection;

import io.temporal.activity.ActivityOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;

public class PaymentWorkflowImpl implements PaymentWorkflow {
    private final PaymentActivities activities = Workflow.newActivityStub(
        PaymentActivities.class,
        ActivityOptions.newBuilder()
            .setStartToCloseTimeout(Duration.ofSeconds(30))
            .build()
    );

    @Override
    public void processPayment(String orderId, int amount, String email) {
        String receiptId = activities.chargeCustomer(orderId, amount);
        activities.sendReceipt(email, receiptId);
    }
}
// @@@SNIPEND
