package io.temporal.docs.designpatterns.activitydependencyinjection;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Keeps payments in memory instead of a database. It's safe for concurrent use, so one instance can
 * serve every Activity execution on a Worker.
 */
public class InMemoryDBClient implements DBClient {
    public record Payment(String orderId, int amount) {}

    private final List<Payment> payments = new CopyOnWriteArrayList<>();

    @Override
    public String processPayment(String orderId, int amount) {
        payments.add(new Payment(orderId, amount));
        return "receipt-" + orderId;
    }

    public List<Payment> payments() {
        return List.copyOf(payments);
    }
}
