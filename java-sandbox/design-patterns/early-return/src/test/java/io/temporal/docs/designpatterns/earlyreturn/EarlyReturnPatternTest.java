package io.temporal.docs.designpatterns.earlyreturn;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EarlyReturnPatternTest {
  private TestWorkflowEnvironment testEnv;
  private WorkflowClient client;
  private final List<String> calls = new CopyOnWriteArrayList<>();

  @BeforeEach
  void setUp() {
    testEnv = TestWorkflowEnvironment.newInstance();
    Worker worker = testEnv.newWorker("transactions");
    worker.registerWorkflowImplementationTypes(TransactionWorkflowImpl.class);
    worker.registerActivitiesImplementations(
        new TransactionActivities.Impl() {
          @Override
          public void completeTransaction(Transaction tx) {
            calls.add("complete");
          }

          @Override
          public void cancelTransaction(Transaction tx) {
            calls.add("cancel");
          }
        });
    testEnv.start();
    client = testEnv.getWorkflowClient();
  }

  @AfterEach
  void tearDown() {
    testEnv.close();
  }

  @Test
  void returnsTheTransactionIdFromTheUpdate() throws Exception {
    TxResult init =
        TransactionClient.startTransaction(
            client, new TransactionRequest(10, "USD"), "transaction-java-1");

    assertTrue(init.id().startsWith("tx-"), init.id());
    assertEquals("Initialization successful", init.message());
    TxResult result =
        client.newUntypedWorkflowStub("transaction-java-1").getResult(TxResult.class);
    assertEquals(new TxResult(init.id(), "Transaction completed successfully."), result);
    assertEquals(List.of("complete"), calls);
  }

  @Test
  void failedInitializationFailsTheUpdateAndCancels() {
    ExecutionException err =
        assertThrows(
            ExecutionException.class,
            () ->
                TransactionClient.startTransaction(
                    client, new TransactionRequest(0, "USD"), "transaction-java-2"));

    assertTrue(err.getCause() instanceof WorkflowUpdateException, String.valueOf(err.getCause()));
    TxResult result =
        client.newUntypedWorkflowStub("transaction-java-2").getResult(TxResult.class);
    assertEquals(new TxResult("", "Transaction cancelled."), result);
    assertEquals(List.of("cancel"), calls);
  }
}
