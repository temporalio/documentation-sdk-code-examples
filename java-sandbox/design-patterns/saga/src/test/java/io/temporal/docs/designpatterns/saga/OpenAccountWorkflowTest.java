package io.temporal.docs.designpatterns.saga;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.temporal.activity.Activity;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.failure.ActivityFailure;
import io.temporal.failure.ApplicationFailure;
import io.temporal.failure.CanceledFailure;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OpenAccountWorkflowTest {
  private static final String TASK_QUEUE = "saga-test";
  private static final OpenAccountRequest REQ =
      new OpenAccountRequest("acct-1", "1 Main St", "client@example.com", "bank-1");

  private TestWorkflowEnvironment env;
  private final List<String> calls = Collections.synchronizedList(new ArrayList<>());

  @BeforeEach
  void setUp() {
    env = TestWorkflowEnvironment.newInstance();
  }

  @AfterEach
  void tearDown() {
    env.close();
  }

  /**
   * Records each Activity's name. Steps named in failOn fail. The step named in hold heartbeats
   * until it's canceled, and counts down started when it begins.
   */
  private class RecordingActivities implements AccountActivities {
    private final Set<String> failOn;
    private final String hold;
    private final CountDownLatch started;

    RecordingActivities(Set<String> failOn, String hold, CountDownLatch started) {
      this.failOn = failOn;
      this.hold = hold;
      this.started = started;
    }

    private void step(String name) {
      calls.add(name);
      if (failOn.contains(name)) {
        throw ApplicationFailure.newNonRetryableFailure(name + " failed", "StepFailed");
      }
      if (name.equals(hold)) {
        started.countDown();
        while (true) {
          try {
            Thread.sleep(100);
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
          }
          Activity.getExecutionContext().heartbeat(null);
        }
      }
    }

    public void createAccount(OpenAccountRequest req) { step("createAccount"); }
    public void addAddress(OpenAccountRequest req) { step("addAddress"); }
    public void addClient(OpenAccountRequest req) { step("addClient"); }
    public void addBankAccount(OpenAccountRequest req) { step("addBankAccount"); }
    public void clearPostalAddresses(OpenAccountRequest req) { step("clearPostalAddresses"); }
    public void removeClient(OpenAccountRequest req) { step("removeClient"); }
    public void disconnectBankAccounts(OpenAccountRequest req) { step("disconnectBankAccounts"); }
  }

  private OpenAccountWorkflow start(Set<String> failOn, String hold, CountDownLatch started) {
    Worker worker = env.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(OpenAccountWorkflowImpl.class);
    worker.registerActivitiesImplementations(new RecordingActivities(failOn, hold, started));
    env.start();
    return env.getWorkflowClient()
        .newWorkflowStub(
            OpenAccountWorkflow.class,
            WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).build());
  }

  private static String rootMessage(WorkflowFailedException e) {
    ActivityFailure activityFailure = assertInstanceOf(ActivityFailure.class, e.getCause());
    return assertInstanceOf(ApplicationFailure.class, activityFailure.getCause()).getOriginalMessage();
  }

  @Test
  void completesWhenEveryStepSucceeds() {
    OpenAccountWorkflow workflow = start(Set.of(), null, null);
    assertEquals("Account acct-1 opened", workflow.openAccount(REQ));
    assertEquals(List.of("createAccount", "addAddress", "addClient", "addBankAccount"), calls);
  }

  @Test
  void compensatesInReverseOrderAndRethrows() {
    OpenAccountWorkflow workflow = start(Set.of("addBankAccount"), null, null);
    WorkflowFailedException e =
        assertThrows(WorkflowFailedException.class, () -> workflow.openAccount(REQ));
    assertEquals("addBankAccount failed", rootMessage(e));
    assertEquals(
        List.of(
            "createAccount", "addAddress", "addClient", "addBankAccount",
            "disconnectBankAccounts", "removeClient", "clearPostalAddresses"),
        calls);
  }

  @Test
  void runsOnlyCompensationsRegisteredBeforeTheFailure() {
    OpenAccountWorkflow workflow = start(Set.of("addClient"), null, null);
    assertThrows(WorkflowFailedException.class, () -> workflow.openAccount(REQ));
    assertEquals(
        List.of("createAccount", "addAddress", "addClient", "removeClient", "clearPostalAddresses"),
        calls);
  }

  @Test
  void keepsCompensatingWhenACompensationFails() {
    OpenAccountWorkflow workflow = start(Set.of("addBankAccount", "removeClient"), null, null);
    WorkflowFailedException e =
        assertThrows(WorkflowFailedException.class, () -> workflow.openAccount(REQ));
    assertEquals("addBankAccount failed", rootMessage(e));
    assertEquals(
        List.of("disconnectBankAccounts", "removeClient", "clearPostalAddresses"),
        calls.subList(calls.size() - 3, calls.size()));
  }

  @Test
  void compensatesWhenTheWorkflowIsCanceled() throws InterruptedException {
    CountDownLatch started = new CountDownLatch(1);
    OpenAccountWorkflow workflow = start(Set.of(), "addBankAccount", started);
    WorkflowClient.start(workflow::openAccount, REQ);
    WorkflowStub stub = WorkflowStub.fromTyped(workflow);

    assertEquals(true, started.await(30, TimeUnit.SECONDS));
    stub.cancel();
    WorkflowFailedException e =
        assertThrows(WorkflowFailedException.class, () -> stub.getResult(String.class));
    assertInstanceOf(CanceledFailure.class, e.getCause());
    assertEquals(
        List.of(
            "createAccount", "addAddress", "addClient", "addBankAccount",
            "disconnectBankAccounts", "removeClient", "clearPostalAddresses"),
        calls);
  }
}
