package io.temporal.docs.designpatterns.parallelexecution;

import io.temporal.failure.ApplicationFailure;

public class ProcessingActivityImpl implements ProcessingActivity {
  /**
   * Items that start with "invalid" fail without retrying, so the error-handling example has a
   * failure to report.
   */
  @Override
  public String process(String item) {
    if (item.startsWith("invalid")) {
      throw ApplicationFailure.newNonRetryableFailure("cannot process " + item, "InvalidItem");
    }
    return "processed " + item;
  }
}
