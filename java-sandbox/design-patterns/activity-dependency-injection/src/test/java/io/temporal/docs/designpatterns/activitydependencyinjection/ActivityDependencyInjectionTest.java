package io.temporal.docs.designpatterns.activitydependencyinjection;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestActivityEnvironment;
import io.temporal.testing.TestWorkflowEnvironment;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ActivityDependencyInjectionTest {
    @Test
    void activitiesUseInjectedDependencies() {
        // The Activities run against in-memory dependencies, with no database or mail server.
        InMemoryDBClient db = new InMemoryDBClient();
        InMemoryEmailClient email = new InMemoryEmailClient();
        TestActivityEnvironment env = TestActivityEnvironment.newInstance();
        try {
            env.registerActivitiesImplementations(new PaymentActivitiesImpl(db, email));
            PaymentActivities activities = env.newActivityStub(PaymentActivities.class);

            String receiptId = activities.chargeCustomer("order-1", 4200);
            activities.sendReceipt("customer@example.com", receiptId);

            assertEquals("receipt-order-1", receiptId);
            assertEquals(List.of(new InMemoryDBClient.Payment("order-1", 4200)), db.payments());
            assertEquals(
                List.of(new InMemoryEmailClient.Email("customer@example.com", "Payment Receipt", "receipt-order-1")),
                email.sent());
        } finally {
            env.close();
        }
    }

    @Test
    void workerSharesInjectedDependencies() {
        // Every Workflow on the Worker uses the one set of dependencies injected at startup.
        InMemoryDBClient db = new InMemoryDBClient();
        InMemoryEmailClient email = new InMemoryEmailClient();
        TestWorkflowEnvironment env = TestWorkflowEnvironment.newInstance();
        try {
            PaymentWorker.createWorker(env.getWorkerFactory(), new PaymentActivitiesImpl(db, email));
            env.start();
            WorkflowClient client = env.getWorkflowClient();
            for (int i = 1; i <= 3; i++) {
                PaymentWorkflow workflow = client.newWorkflowStub(
                    PaymentWorkflow.class,
                    WorkflowOptions.newBuilder()
                        .setTaskQueue(PaymentWorker.TASK_QUEUE)
                        .setWorkflowId("payment-" + UUID.randomUUID())
                        .build());
                workflow.processPayment("order-" + i, i * 100, "customer" + i + "@example.com");
            }
        } finally {
            env.close();
        }

        List<InMemoryDBClient.Payment> payments = new ArrayList<>(db.payments());
        payments.sort(Comparator.comparing(InMemoryDBClient.Payment::orderId));
        assertEquals(
            List.of(
                new InMemoryDBClient.Payment("order-1", 100),
                new InMemoryDBClient.Payment("order-2", 200),
                new InMemoryDBClient.Payment("order-3", 300)),
            payments);
        List<InMemoryEmailClient.Email> sent = new ArrayList<>(email.sent());
        sent.sort(Comparator.comparing(InMemoryEmailClient.Email::to));
        assertEquals(
            List.of(
                new InMemoryEmailClient.Email("customer1@example.com", "Payment Receipt", "receipt-order-1"),
                new InMemoryEmailClient.Email("customer2@example.com", "Payment Receipt", "receipt-order-2"),
                new InMemoryEmailClient.Email("customer3@example.com", "Payment Receipt", "receipt-order-3")),
            sent);
    }
}
