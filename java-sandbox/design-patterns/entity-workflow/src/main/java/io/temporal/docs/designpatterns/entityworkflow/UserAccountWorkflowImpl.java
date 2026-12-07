package io.temporal.docs.designpatterns.entityworkflow;

import io.temporal.activity.ActivityOptions;
import io.temporal.failure.ApplicationFailure;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.util.Optional;

// @@@SNIPSTART java-pattern-entity-workflow-workflow
public class UserAccountWorkflowImpl implements UserAccountWorkflow {
  private final UserActivities activities =
      Workflow.newActivityStub(
          UserActivities.class,
          ActivityOptions.newBuilder().setStartToCloseTimeout(Duration.ofSeconds(30)).build());

  private String userId;
  private UserState state = new UserState();
  private boolean deleted = false;

  @Override
  public void run(UserAccountInput input) {
    this.userId = input.userId();
    // On Continue-As-New, restore the state carried from the previous run
    if (input.state().isPresent()) {
      this.state = input.state().get();
    } else {
      state.setStatus("ACTIVE");
      state.setCreatedAt(Workflow.currentTimeMillis());
    }

    // Run until deleted or Continue-As-New is needed
    Workflow.await(() -> deleted || Workflow.getInfo().isContinueAsNewSuggested());

    // Let in-flight handlers finish before completing or continuing
    Workflow.await(() -> Workflow.isEveryHandlerFinished());

    if (!deleted) {
      // Carry current state forward so it is not reset on the new run
      Workflow.continueAsNew(new UserAccountInput(userId, Optional.of(state)));
    }

    state.setStatus("DELETED");
    state.setDeletedAt(Workflow.currentTimeMillis());
  }

  @Override
  public void updateProfile(ProfileData data) {
    validateNotDeleted();
    activities.validateProfile(data);
    state.setProfile(data);
    state.setUpdatedAt(Workflow.currentTimeMillis());
  }

  @Override
  public void changeEmail(String newEmail) {
    validateNotDeleted();
    activities.sendVerificationEmail(userId, newEmail);
    state.setPendingEmail(newEmail);
    state.setUpdatedAt(Workflow.currentTimeMillis());
  }

  @Override
  public void suspend() {
    if (!deleted && !"SUSPENDED".equals(state.getStatus())) {
      state.setStatus("SUSPENDED");
      state.setUpdatedAt(Workflow.currentTimeMillis());
    }
  }

  @Override
  public void reactivate() {
    if (!deleted && "SUSPENDED".equals(state.getStatus())) {
      state.setStatus("ACTIVE");
      state.setUpdatedAt(Workflow.currentTimeMillis());
    }
  }

  @Override
  public void delete() {
    deleted = true;
  }

  @Override
  public UserState getState() {
    return state;
  }

  private void validateNotDeleted() {
    if (deleted) {
      // ApplicationFailure fails the Update. Other exceptions fail the Workflow Task.
      throw ApplicationFailure.newFailure("User account is deleted", "AccountDeleted");
    }
  }
}
// @@@SNIPEND
