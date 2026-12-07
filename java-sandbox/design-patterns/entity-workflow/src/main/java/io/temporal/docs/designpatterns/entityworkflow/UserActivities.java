package io.temporal.docs.designpatterns.entityworkflow;

import io.temporal.activity.ActivityInterface;
import io.temporal.failure.ApplicationFailure;

@ActivityInterface
public interface UserActivities {
  void validateProfile(ProfileData data);

  void sendVerificationEmail(String userId, String newEmail);

  class Impl implements UserActivities {
    /** Rejects a profile whose email address has no "@". */
    @Override
    public void validateProfile(ProfileData data) {
      if (!data.email().contains("@")) {
        throw ApplicationFailure.newNonRetryableFailure(
            "invalid email address: " + data.email(), "InvalidProfile");
      }
    }

    @Override
    public void sendVerificationEmail(String userId, String newEmail) {}
  }
}
