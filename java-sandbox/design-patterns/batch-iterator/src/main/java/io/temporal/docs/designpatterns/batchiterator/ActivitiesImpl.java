package io.temporal.docs.designpatterns.batchiterator;

import java.util.List;
import java.util.stream.IntStream;

public class ActivitiesImpl implements Activities {
  // Stands in for a paginated data source, such as a database table or an API.
  private static final List<Record> RECORDS =
      IntStream.range(0, 250).mapToObj(i -> new Record("record-" + i)).toList();

  @Override
  public List<Record> fetchPage(int offset, int limit) {
    int from = Math.min(offset, RECORDS.size());
    return RECORDS.subList(from, Math.min(offset + limit, RECORDS.size()));
  }

  @Override
  public void processRecord(Record record) {
    System.out.println("Processing " + record.id);
  }
}
