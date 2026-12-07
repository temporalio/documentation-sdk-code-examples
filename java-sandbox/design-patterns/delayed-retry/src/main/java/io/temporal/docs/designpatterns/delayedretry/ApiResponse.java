package io.temporal.docs.designpatterns.delayedretry;

import java.util.Map;

public record ApiResponse(int statusCode, Map<String, String> headers, String body) {
  public int getStatusCode() {
    return statusCode;
  }

  public int getHeaderInt(String name, int defaultValue) {
    String value = headers.get(name);
    return value == null ? defaultValue : Integer.parseInt(value);
  }

  public String getBody() {
    return body;
  }
}
