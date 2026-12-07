package io.temporal.docs.designpatterns.approval;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface NotificationActivities {
  /** Notifies a manager that a request needs their approval. */
  void sendEscalationEmail();

  class Impl implements NotificationActivities {
    @Override
    public void sendEscalationEmail() {}
  }
}
