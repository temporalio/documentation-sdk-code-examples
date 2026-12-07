package io.temporal.docs.designpatterns.delayedcallback;

import io.temporal.activity.ActivityInterface;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

@ActivityInterface
public interface Activities {
  String processPayment(Shared.PaymentPayload payment);

  void sendWebhookCallback(Shared.CallbackInput input);

  class Impl implements Activities {
    private final HttpClient http = HttpClient.newHttpClient();

    @Override
    public String processPayment(Shared.PaymentPayload payment) {
      return "Payment " + payment.paymentId() + " processed for " + payment.amount();
    }

    /** POSTs the data to the callback URL. A failed request fails the attempt, so Temporal retries it. */
    @Override
    public void sendWebhookCallback(Shared.CallbackInput input) {
      HttpRequest request =
          HttpRequest.newBuilder(URI.create(input.callbackUrl()))
              .header("Content-Type", "application/json")
              .POST(HttpRequest.BodyPublishers.ofString("{\"data\":\"" + input.data() + "\"}"))
              .build();
      try {
        HttpResponse<Void> response = http.send(request, HttpResponse.BodyHandlers.discarding());
        if (response.statusCode() >= 400) {
          throw new IllegalStateException("Callback returned HTTP " + response.statusCode());
        }
      } catch (IOException | InterruptedException e) {
        throw io.temporal.activity.Activity.wrap(e);
      }
    }
  }
}
