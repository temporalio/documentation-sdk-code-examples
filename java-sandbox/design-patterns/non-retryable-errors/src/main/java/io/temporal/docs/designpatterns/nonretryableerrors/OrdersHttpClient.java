package io.temporal.docs.designpatterns.nonretryableerrors;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A stand-in for the orders HTTP API. Order IDs choose the response: "missing" returns 404,
 * "invalid" returns 422, "flaky" returns 503 once and then 200, and anything else returns 200.
 */
public class OrdersHttpClient {
  public final List<String> requests = new CopyOnWriteArrayList<>();

  public HttpResponse post(String path) {
    requests.add(path);
    String orderId = path.split("/")[2];
    if (orderId.equals("missing")) {
      return new HttpResponse(404, null, null);
    }
    if (orderId.equals("invalid")) {
      return new HttpResponse(422, "quantity must be positive", null);
    }
    if (orderId.equals("flaky") && requests.stream().filter(path::equals).count() == 1) {
      return new HttpResponse(503, null, null);
    }
    return new HttpResponse(200, null, "conf-" + orderId);
  }
}
