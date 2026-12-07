package io.temporal.docs.designpatterns.nonretryableerrors;

import io.temporal.failure.ApplicationFailure;

/** Leaves the retry decision to the Workflow's RetryOptions. */
public class PolicyProcessOrderActivityImpl implements ProcessOrderActivity {
  private final OrdersHttpClient httpClient;

  public PolicyProcessOrderActivityImpl(OrdersHttpClient httpClient) {
    this.httpClient = httpClient;
  }

  @Override
  // @@@SNIPSTART java-pattern-non-retryable-errors-policy-activity
  public String processOrder(String orderId) {
    HttpResponse response = httpClient.post("/orders/" + orderId + "/process");
    if (response.getStatusCode() == 404) {
      // Use newFailure, not newNonRetryableFailure
      throw ApplicationFailure.newFailure("Order " + orderId + " not found", "OrderNotFoundError");
    }
    if (response.getStatusCode() == 422) {
      throw ApplicationFailure.newFailure(
          "Order " + orderId + " rejected: " + response.getErrorDetail(), "ValidationError");
    }
    if (response.getStatusCode() >= 500) {
      throw new IllegalStateException("Orders API returned " + response.getStatusCode());
    }
    return response.getConfirmationId();
  }
  // @@@SNIPEND
}
