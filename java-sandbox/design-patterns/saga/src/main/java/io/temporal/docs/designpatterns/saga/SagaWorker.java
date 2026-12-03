package io.temporal.docs.designpatterns.saga;

import io.temporal.client.WorkflowClient;
import io.temporal.envconfig.ClientConfigProfile;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import java.io.IOException;

public class SagaWorker {
  public static final String TASK_QUEUE = "design-patterns-saga";

  public static void main(String[] args) throws IOException {
    WorkflowClient client = connect();
    WorkerFactory factory = WorkerFactory.newInstance(client);
    Worker worker = factory.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(OpenAccountWorkflowImpl.class);
    worker.registerActivitiesImplementations(new AccountActivitiesImpl());
    factory.start();
  }

  // Loads connection settings from the environment configuration
  // (TEMPORAL_ADDRESS, TEMPORAL_PROFILE, or the TOML config file). With nothing
  // configured, the client connects to a local dev server.
  static WorkflowClient connect() throws IOException {
    ClientConfigProfile profile = ClientConfigProfile.load();
    WorkflowServiceStubs service =
        WorkflowServiceStubs.newServiceStubs(profile.toWorkflowServiceStubsOptions());
    return WorkflowClient.newInstance(service, profile.toWorkflowClientOptions());
  }
}
