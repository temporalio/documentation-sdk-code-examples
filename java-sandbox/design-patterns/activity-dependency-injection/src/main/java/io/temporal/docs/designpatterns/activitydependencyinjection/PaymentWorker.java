// @@@SNIPSTART java-pattern-activity-dependency-injection-worker
package io.temporal.docs.designpatterns.activitydependencyinjection;

import io.temporal.client.WorkflowClient;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;

public class PaymentWorker {
    public static final String TASK_QUEUE = "payment";

    public static void main(String[] args) {
        WorkflowServiceStubs service = WorkflowServiceStubs.newLocalServiceStubs();
        WorkflowClient client = WorkflowClient.newInstance(service);
        WorkerFactory factory = WorkerFactory.newInstance(client);

        // Inject dependencies at Worker startup
        createWorker(factory, new PaymentActivitiesImpl(
            new InMemoryDBClient(),
            new InMemoryEmailClient()
        ));

        factory.start();
    }

    public static Worker createWorker(WorkerFactory factory, PaymentActivities activities) {
        Worker worker = factory.newWorker(TASK_QUEUE);
        worker.registerWorkflowImplementationTypes(PaymentWorkflowImpl.class);
        worker.registerActivitiesImplementations(activities);
        return worker;
    }
}
// @@@SNIPEND
