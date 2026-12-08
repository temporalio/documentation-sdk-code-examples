package io.temporal.docs.designpatterns.workerspecifictaskqueue;

// @@@SNIPSTART java-pattern-worker-specific-taskqueue-worker
import io.temporal.client.WorkflowClient;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.UUID;

public class FileProcessingWorker {
  public static void main(String[] args) throws UnknownHostException {
    WorkflowServiceStubs service = WorkflowServiceStubs.newLocalServiceStubs();
    WorkflowClient client = WorkflowClient.newInstance(service);

    String hostTaskQueue =
        "FileProcessing-" + InetAddress.getLocalHost().getHostName() + "-" + UUID.randomUUID();

    WorkerFactory factory = WorkerFactory.newInstance(client);
    createWorkers(factory, hostTaskQueue);
    factory.start();
  }

  public static void createWorkers(WorkerFactory factory, String hostTaskQueue) {
    StoreActivitiesImpl activities = new StoreActivitiesImpl(hostTaskQueue);

    Worker defaultWorker = factory.newWorker(Shared.DEFAULT_TASK_QUEUE);
    defaultWorker.registerWorkflowImplementationTypes(FileProcessingWorkflowImpl.class);
    defaultWorker.registerActivitiesImplementations(activities);

    Worker hostWorker = factory.newWorker(hostTaskQueue);
    hostWorker.registerActivitiesImplementations(activities);
  }
}
// @@@SNIPEND
