package io.temporal.docs.designpatterns.fanoutchildworkflows;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface Activities {
  /** Processes one record, fetched by its position in the record set. */
  void processRecord(int index);
}
