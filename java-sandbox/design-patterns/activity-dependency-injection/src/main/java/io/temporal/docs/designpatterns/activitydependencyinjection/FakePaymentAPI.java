package io.temporal.docs.designpatterns.activitydependencyinjection;

import java.util.concurrent.atomic.AtomicInteger;

/** Counts its calls and fails every call while it is down. */
public class FakePaymentAPI implements PaymentAPI {
    private final boolean down;
    private final AtomicInteger calls = new AtomicInteger();

    public FakePaymentAPI(boolean down) {
        this.down = down;
    }

    public FakePaymentAPI() {
        this(false);
    }

    @Override
    public String charge(String orderId, int amount) {
        calls.incrementAndGet();
        if (down) {
            throw new IllegalStateException("payment API unavailable");
        }
        return "charge-" + orderId;
    }

    public int calls() {
        return calls.get();
    }
}
