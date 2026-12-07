package io.temporal.docs.designpatterns.continueasnew;

import io.temporal.activity.ActivityInterface;
import java.util.ArrayList;
import java.util.List;

@ActivityInterface
public interface DataActivities {
  /** Returns up to size records that come after cursor. An empty cursor starts from the beginning. */
  List<Record> fetchBatch(String cursor, int size);

  /** Handles one record. */
  void process(Record record);

  class Impl implements DataActivities {
    /** The size of the sample data source. */
    public static final int TOTAL_RECORDS = 250;

    @Override
    public List<Record> fetchBatch(String cursor, int size) {
      List<Record> batch = new ArrayList<>();
      for (int n = 1; n <= TOTAL_RECORDS && batch.size() < size; n++) {
        String id = String.format("record-%04d", n); // IDs sort in record order
        if (id.compareTo(cursor) > 0) {
          batch.add(new Record(id));
        }
      }
      return batch;
    }

    @Override
    public void process(Record record) {}
  }
}
