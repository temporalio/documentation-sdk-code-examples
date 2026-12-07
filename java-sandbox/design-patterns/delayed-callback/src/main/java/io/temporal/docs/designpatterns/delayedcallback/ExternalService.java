package io.temporal.docs.designpatterns.delayedcallback;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A stand-in for the external job system in Pattern 3. It keeps each job's task token so the
 * callback handler can find it, as a database row would.
 */
public final class ExternalService {
  public static final Map<String, byte[]> TASK_TOKENS = new ConcurrentHashMap<>();
  private static final AtomicInteger IDS = new AtomicInteger();

  public static String submit(String payload, byte[] taskToken) {
    String jobId = "job-" + IDS.incrementAndGet();
    TASK_TOKENS.put(jobId, taskToken);
    return jobId;
  }

  private ExternalService() {}
}
