package io.temporal.docs.designpatterns.resumableactivity;

import io.temporal.activity.ActivityInterface;
import io.temporal.failure.ApplicationFailure;
import java.util.UUID;

@ActivityInterface
public interface TransferActivities {
  String executeTransfer(TransferInput transfer);

  /**
   * Accounts whose number starts with "invalid" don't exist, which needs a human correction, not a
   * retry.
   */
  class Impl implements TransferActivities {
    @Override
    public String executeTransfer(TransferInput transfer) {
      if (transfer.getToAccount().startsWith("invalid")) {
        throw ApplicationFailure.newNonRetryableFailure(
            "Account " + transfer.getToAccount() + " not found", "AccountNotFoundError");
      }
      return "tx-" + UUID.randomUUID();
    }
  }
}
