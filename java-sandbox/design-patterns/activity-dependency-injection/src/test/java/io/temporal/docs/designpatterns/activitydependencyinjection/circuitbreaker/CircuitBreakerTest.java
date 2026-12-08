package io.temporal.docs.designpatterns.activitydependencyinjection.circuitbreaker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.temporal.docs.designpatterns.activitydependencyinjection.FakePaymentAPI;
import io.temporal.docs.designpatterns.activitydependencyinjection.InMemoryEmailClient;
import io.temporal.docs.designpatterns.activitydependencyinjection.PaymentActivities;
import io.temporal.failure.ActivityFailure;
import io.temporal.failure.ApplicationFailure;
import io.temporal.testing.TestActivityEnvironment;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class CircuitBreakerTest {
    private static final int ATTEMPTS = 30;

    /** Calls chargeCustomer ATTEMPTS times against a payment API that is down; returns each error type. */
    private static List<String> chargeWhileDown(FakePaymentAPI api, Supplier<CircuitBreaker> breakerFor) {
        List<String> types = new ArrayList<>();
        for (int i = 0; i < ATTEMPTS; i++) {
            TestActivityEnvironment env = TestActivityEnvironment.newInstance();
            try {
                env.registerActivitiesImplementations(
                    new PaymentActivitiesImpl(api, new InMemoryEmailClient(), breakerFor.get()));
                PaymentActivities activities = env.newActivityStub(PaymentActivities.class);
                ActivityFailure failure =
                    assertThrows(ActivityFailure.class, () -> activities.chargeCustomer("order-1", 100));
                types.add(((ApplicationFailure) failure.getCause()).getType());
            } finally {
                env.close();
            }
        }
        return types;
    }

    // One breaker shared by every execution records each failure. Once its 20-call window is full and
    // at least half failed, it opens and fails calls without reaching the API.
    @Test
    void sharedBreakerOpens() {
        FakePaymentAPI api = new FakePaymentAPI(true);
        CircuitBreaker breaker = PaymentWorker.newBreaker();

        List<String> types = chargeWhileDown(api, () -> breaker);

        assertEquals(20, api.calls());
        assertEquals(CircuitBreaker.State.OPEN, breaker.getState());
        assertEquals(Collections.nCopies(20, IllegalStateException.class.getName()), types.subList(0, 20));
        assertEquals(
            Collections.nCopies(ATTEMPTS - 20, CallNotPermittedException.class.getName()),
            types.subList(20, ATTEMPTS));
    }

    // A new breaker per execution starts with empty counters every time, so it never opens and every
    // call reaches the API.
    @Test
    void breakerPerExecutionNeverOpens() {
        FakePaymentAPI api = new FakePaymentAPI(true);

        chargeWhileDown(api, PaymentWorker::newBreaker);

        assertEquals(ATTEMPTS, api.calls());
    }

    @Test
    void breakerPassesResultThrough() {
        TestActivityEnvironment env = TestActivityEnvironment.newInstance();
        try {
            env.registerActivitiesImplementations(
                new PaymentActivitiesImpl(new FakePaymentAPI(), new InMemoryEmailClient(), PaymentWorker.newBreaker()));
            PaymentActivities activities = env.newActivityStub(PaymentActivities.class);
            assertEquals("charge-order-1", activities.chargeCustomer("order-1", 100));
        } finally {
            env.close();
        }
    }
}
