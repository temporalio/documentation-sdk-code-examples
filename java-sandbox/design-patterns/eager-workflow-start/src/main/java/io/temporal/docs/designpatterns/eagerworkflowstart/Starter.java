package io.temporal.docs.designpatterns.eagerworkflowstart;

// @@@SNIPSTART java-pattern-eager-workflow-start-starter
// Starter.java — starts the Worker in the same process, then executes the Workflow eagerly
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;

public class Starter {
  public static void main(String[] args) {
    WorkflowServiceStubs service = WorkflowServiceStubs.newLocalServiceStubs();
    WorkflowClient client = WorkflowClient.newInstance(service);

    Transaction result = runTransaction(client);
    System.out.printf(
        "Transaction complete: ID=%s Status=%s%n", result.id(), result.status());
    service.shutdown();
  }

  public static Transaction runTransaction(WorkflowClient client) {
    // The Worker must share this process and client for eager dispatch.
    WorkerFactory factory = WorkerFactory.newInstance(client);
    Worker worker = factory.newWorker(Shared.TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(TransactionWorkflowImpl.class);
    worker.registerActivitiesImplementations(new ActivitiesImpl());
    factory.start();

    try {
      TransactionWorkflow workflow =
          client.newWorkflowStub(
              TransactionWorkflow.class,
              WorkflowOptions.newBuilder()
                  .setTaskQueue(Shared.TASK_QUEUE)
                  .setWorkflowId("eager-workflow-start-demo")
                  .setDisableEagerExecution(false) // false = enable eager dispatch
                  .build());

      return workflow.processTransaction(new TransactionRequest(100.00, "USD"));
    } finally {
      factory.shutdown();
    }
  }
}
// @@@SNIPEND
