package io.temporal.docs.designpatterns.entityworkflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EntityWorkflowPatternTest {
  private static final String TASK_QUEUE = "entity-workflow";

  private TestWorkflowEnvironment testEnv;
  private WorkflowClient client;

  @BeforeEach
  void setUp() {
    testEnv = TestWorkflowEnvironment.newInstance();
    Worker worker = testEnv.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(UserAccountWorkflowImpl.class);
    worker.registerActivitiesImplementations(new UserActivities.Impl());
    client = testEnv.getWorkflowClient();
  }

  @AfterEach
  void tearDown() {
    testEnv.close();
  }

  private UserAccountWorkflow start(String userId, Optional<UserState> state) {
    UserAccountWorkflow workflow =
        client.newWorkflowStub(
            UserAccountWorkflow.class,
            WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).setWorkflowId(userId).build());
    WorkflowClient.start(workflow::run, new UserAccountInput(userId, state));
    return workflow;
  }

  @Test
  void handlersChangeTheEntityAndDeleteCompletesIt() {
    testEnv.start();
    UserAccountWorkflow workflow = start("user-java-1", Optional.empty());
    ProfileData profile = new ProfileData("Ada", "ada@example.com");

    workflow.updateProfile(profile);
    assertEquals(profile, workflow.getState().getProfile());

    assertThrows(
        WorkflowUpdateException.class,
        () -> workflow.updateProfile(new ProfileData("Ada", "nope")));
    assertEquals(profile, workflow.getState().getProfile());

    workflow.changeEmail("ada@new.example.com");
    assertEquals("ada@new.example.com", workflow.getState().getPendingEmail());

    workflow.suspend();
    assertEquals("SUSPENDED", workflow.getState().getStatus());
    workflow.reactivate();
    assertEquals("ACTIVE", workflow.getState().getStatus());

    workflow.delete();
    WorkflowStub.fromTyped(workflow).getResult(Void.class);
    assertEquals("DELETED", workflow.getState().getStatus());
  }

  @Test
  void updateInFlightFinishesBeforeDeleteCompletesTheWorkflow() throws Exception {
    // The Worker isn't running yet, so the Update and the delete Signal reach the
    // Workflow in the same Workflow Task. The Update's Activity is still running
    // when the Workflow sees the delete.
    UserAccountWorkflow workflow = start("user-java-2", Optional.empty());
    ProfileData profile = new ProfileData("Ada", "ada@example.com");
    CompletableFuture<Void> update = CompletableFuture.runAsync(() -> workflow.updateProfile(profile));
    Thread.sleep(1000);
    workflow.delete();
    testEnv.start();

    // The Update completes successfully instead of being cut off by the delete,
    // and the Workflow then completes.
    update.get(15, TimeUnit.SECONDS);
    WorkflowStub.fromTyped(workflow).getResult(Void.class);
  }

  @Test
  void stateCarriedFromThePreviousRunIsRestored() {
    testEnv.start();
    UserState carried = new UserState();
    carried.setStatus("SUSPENDED");
    carried.setProfile(new ProfileData("Ada", "ada@example.com"));
    carried.setCreatedAt(1234);

    UserAccountWorkflow workflow = start("user-java-3", Optional.of(carried));

    UserState state = workflow.getState();
    assertEquals("SUSPENDED", state.getStatus());
    assertEquals(new ProfileData("Ada", "ada@example.com"), state.getProfile());
    assertEquals(1234, state.getCreatedAt());
  }
}
