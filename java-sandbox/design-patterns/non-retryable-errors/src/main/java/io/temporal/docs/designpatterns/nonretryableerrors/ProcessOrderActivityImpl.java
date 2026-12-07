package io.temporal.docs.designpatterns.nonretryableerrors;

// @@@SNIPSTART java-pattern-non-retryable-errors-throw-site
import io.temporal.failure.ApplicationFailure;

public class ProcessOrderActivityImpl implements ProcessOrderActivity {
  private final OrdersHttpClient httpClient;

  public ProcessOrderActivityImpl(OrdersHttpClient httpClient) {
    this.httpClient = httpClient;
  }

  @Override
  public String processOrder(String orderId) {
    HttpResponse response = httpClient.post("/orders/" + orderId + "/process");
    if (response.getStatusCode() == 404) {
      throw ApplicationFailure.newNonRetryableFailure(
          "Order " + orderId + " not found", "OrderNotFoundError");
    }
    if (response.getStatusCode() == 422) {
      throw ApplicationFailure.newNonRetryableFailure(
          "Order " + orderId + " rejected: " + response.getErrorDetail(), "ValidationError");
    }
    if (response.getStatusCode() >= 500) {
      throw new IllegalStateException("Orders API returned " + response.getStatusCode());
    }
    return response.getConfirmationId();
  }
}
// @@@SNIPEND
