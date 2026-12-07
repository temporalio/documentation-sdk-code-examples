package io.temporal.docs.designpatterns.batchiterator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class BatchIteratorPatternTest {
  static class FakeDataSource implements Activities {
    final List<Record> records;
    final List<Integer> fetchedOffsets = new ArrayList<>();
    final List<String> processed = new ArrayList<>();

    FakeDataSource(int count) {
      records = ids(count).stream().map(Record::new).toList();
    }

    @Override
    public synchronized List<Record> fetchPage(int offset, int limit) {
      fetchedOffsets.add(offset);
      int from = Math.min(offset, records.size());
      return records.subList(from, Math.min(offset + limit, records.size()));
    }

    @Override
    public synchronized void processRecord(Record record) {
      processed.add(record.id);
    }
  }

  static List<String> ids(int count) {
    return IntStream.range(0, count).mapToObj(i -> "record-" + i).toList();
  }

  static int runBatch(FakeDataSource source) {
    try (TestWorkflowEnvironment env = TestWorkflowEnvironment.newInstance()) {
      Worker worker = env.newWorker(Shared.TASK_QUEUE);
      worker.registerWorkflowImplementationTypes(BatchIteratorWorkflowImpl.class);
      worker.registerActivitiesImplementations(source);
      env.start();
      WorkflowClient client = env.getWorkflowClient();
      BatchIteratorWorkflow workflow =
          client.newWorkflowStub(
              BatchIteratorWorkflow.class,
              WorkflowOptions.newBuilder()
                  .setTaskQueue(Shared.TASK_QUEUE)
                  .setWorkflowId("batch-iterator-java")
                  .build());
      return workflow.run(0, 0);
    }
  }

  @Test
  void processesOnePagePerRunUntilAShortPage() {
    FakeDataSource source = new FakeDataSource(250);
    assertEquals(250, runBatch(source));
    // Each run fetched one page, at the offset the previous run passed to Continue-As-New.
    assertEquals(List.of(0, 100, 200), source.fetchedOffsets);
    // Every record was processed exactly once, in order.
    assertEquals(ids(250), source.processed);
  }

  @Test
  void stopsOnAnEmptyPageWhenTheCountIsAMultipleOfThePageSize() {
    FakeDataSource source = new FakeDataSource(200);
    assertEquals(200, runBatch(source));
    // The third run fetched an empty page and returned instead of continuing.
    assertEquals(List.of(0, 100, 200), source.fetchedOffsets);
    assertEquals(ids(200), source.processed);
  }
}
