package io.temporal.docs.designpatterns.delayedcallback;

// @@@SNIPSTART java-pattern-delayed-callback-starter
import io.temporal.client.BatchRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.serviceclient.WorkflowServiceStubs;

public class Starter {
  public static String sendWebhook(WorkflowClient client) {
    String orderId = "order-" + System.currentTimeMillis();
    Shared.PaymentPayload payment =
        new Shared.PaymentPayload("pay-" + System.currentTimeMillis(), 99.99);

    OrderWorkflow workflow =
        client.newWorkflowStub(
            OrderWorkflow.class,
            WorkflowOptions.newBuilder()
                .setTaskQueue(Shared.TASK_QUEUE)
                .setWorkflowId("order-" + orderId)
                .build());

    System.out.println("Sending webhook for order " + orderId);

    // Signal-with-Start: atomically starts the workflow (if not running) and
    // delivers the payment signal — this is exactly what your HTTP handler would do.
    BatchRequest request = client.newSignalWithStartRequest();
    request.add(workflow::run, new Shared.OrderInput(orderId, 99.99));
    request.add(workflow::paymentReceived, payment);
    client.signalWithStart(request);
    System.out.println("Webhook signal sent: " + payment.paymentId());

    // Wait for the workflow to complete
    String result = WorkflowStub.fromTyped(workflow).getResult(String.class);
    System.out.println("Order completed: " + result);
    return result;
  }

  public static void main(String[] args) {
    WorkflowServiceStubs service = WorkflowServiceStubs.newLocalServiceStubs();
    WorkflowClient client = WorkflowClient.newInstance(service);
    sendWebhook(client);
    System.exit(0);
  }
}
// @@@SNIPEND
