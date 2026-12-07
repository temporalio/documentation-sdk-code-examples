package io.temporal.docs.designpatterns.fixedcountretries;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface PaymentActivities {
  /** Calls a paid payment API. Each attempt costs money. */
  String chargePaymentApi(String orderId);

  /** Sends an email. A second attempt would send a duplicate. */
  String sendWelcomeEmail(String userId);
}
