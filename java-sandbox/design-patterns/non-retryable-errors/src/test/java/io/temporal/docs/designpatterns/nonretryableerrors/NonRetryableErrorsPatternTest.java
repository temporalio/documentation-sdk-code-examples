package io.temporal.docs.designpatterns.nonretryableerrors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.temporal.client.WorkflowOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.failure.ApplicationFailure;
import io.temporal.testing.TestActivityEnvironment;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class NonRetryableErrorsPatternTest {
  @ParameterizedTest
  @CsvSource({"missing, OrderNotFoundError", "invalid, ValidationError"})
  void throwSiteMarksPermanentErrorsNonRetryable(String orderId, String type) {
    TestActivityEnvironment env = TestActivityEnvironment.newInstance();
    try {
      env.registerActivitiesImplementations(new ProcessOrderActivityImpl(new OrdersHttpClient()));
      ProcessOrderActivity activity = env.newActivityStub(ProcessOrderActivity.class);

      ActivityFailure failure =
          assertThrows(ActivityFailure.class, () -> activity.processOrder(orderId));

      ApplicationFailure cause = (ApplicationFailure) failure.getCause();
      assertEquals(type, cause.getType());
      assertTrue(cause.isNonRetryable());
      // getMessage() adds the type and flags, so the Workflow reads getOriginalMessage().
      assertTrue(cause.getMessage().contains("type='" + type + "'"), cause.getMessage());
    } finally {
      env.close();
    }
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "missing | Order not found: Order missing not found | 1",
        "invalid | Order rejected: Order invalid rejected: quantity must be positive | 1",
        "flaky | conf-flaky | 2",
        "ok | conf-ok | 1"
      })
  void workflowStopsOnListedTypesAndHandlesThem(String orderId, String expected, int attempts) {
    OrdersHttpClient httpClient = new OrdersHttpClient();
    try (TestWorkflowEnvironment env = TestWorkflowEnvironment.newInstance()) {
      Worker worker = env.newWorker("orders");
      worker.registerWorkflowImplementationTypes(OrderWorkflowImpl.class);
      worker.registerActivitiesImplementations(new PolicyProcessOrderActivityImpl(httpClient));
      env.start();
      OrderWorkflow workflow =
          env.getWorkflowClient()
              .newWorkflowStub(
                  OrderWorkflow.class,
                  WorkflowOptions.newBuilder()
                      .setTaskQueue("orders")
                      .setWorkflowId("order-" + UUID.randomUUID())
                      .build());

      assertEquals(expected, workflow.run(orderId));
      assertEquals(attempts, httpClient.requests.size());
      assertEquals("/orders/" + orderId + "/process", httpClient.requests.get(0));
    }
  }
}
