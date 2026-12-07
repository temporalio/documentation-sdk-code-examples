package io.temporal.docs.designpatterns.nonretryableerrors;

public record HttpResponse(int statusCode, String errorDetail, String confirmationId) {
  public int getStatusCode() {
    return statusCode;
  }

  public String getErrorDetail() {
    return errorDetail;
  }

  public String getConfirmationId() {
    return confirmationId;
  }
}
