// @@@SNIPSTART java-pattern-activity-dependency-injection-breaker-worker
package io.temporal.docs.designpatterns.activitydependencyinjection.circuitbreaker;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.temporal.client.WorkflowClient;
import io.temporal.docs.designpatterns.activitydependencyinjection.FakePaymentAPI;
import io.temporal.docs.designpatterns.activitydependencyinjection.InMemoryEmailClient;
import io.temporal.docs.designpatterns.activitydependencyinjection.PaymentWorkflowImpl;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import java.time.Duration;

public class PaymentWorker {
    public static void main(String[] args) {
        WorkflowServiceStubs service = WorkflowServiceStubs.newLocalServiceStubs();
        WorkflowClient client = WorkflowClient.newInstance(service);
        WorkerFactory factory = WorkerFactory.newInstance(client);

        Worker worker = factory.newWorker("payment");
        worker.registerWorkflowImplementationTypes(PaymentWorkflowImpl.class);

        // Construct the breaker once at Worker startup so its failure
        // counters are shared across all Activity executions.
        worker.registerActivitiesImplementations(
            new PaymentActivitiesImpl(new FakePaymentAPI(), new InMemoryEmailClient(), newBreaker())
        );

        factory.start();
    }

    public static CircuitBreaker newBreaker() {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
            .failureRateThreshold(50)                        // percent
            .waitDurationInOpenState(Duration.ofSeconds(30)) // cool-down
            .slidingWindowSize(20)
            .build();
        return CircuitBreaker.of("payment-api", config);
    }
}
// @@@SNIPEND
