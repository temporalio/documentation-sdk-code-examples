package io.temporal.docs.designpatterns.batchiterator;

import io.temporal.activity.ActivityInterface;
import java.util.List;

@ActivityInterface
public interface Activities {
  /** Returns up to limit records, starting at offset. */
  List<Record> fetchPage(int offset, int limit);

  /** Processes one record. Make it idempotent: it can run more than once. */
  void processRecord(Record record);
}
