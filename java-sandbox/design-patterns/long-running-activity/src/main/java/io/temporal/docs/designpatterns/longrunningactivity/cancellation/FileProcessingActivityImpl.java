package io.temporal.docs.designpatterns.longrunningactivity.cancellation;

import io.temporal.activity.Activity;
import io.temporal.activity.ActivityExecutionContext;
import io.temporal.client.ActivityCompletionException;
import io.temporal.docs.designpatterns.longrunningactivity.FileProcessingActivity;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.Optional;

// @@@SNIPSTART java-pattern-long-running-activity-cancellation
public class FileProcessingActivityImpl implements FileProcessingActivity {
  @Override
  public void processLargeFile(String filePath) {
    ActivityExecutionContext context = Activity.getExecutionContext();
    Optional<Integer> lastProcessedLine = context.getHeartbeatDetails(Integer.class);
    int currentLine = lastProcessedLine.orElse(0);

    try (BufferedReader reader = new BufferedReader(new FileReader(filePath))) {
      for (int i = 0; i < currentLine; i++) {
        reader.readLine();
      }

      String line;
      while ((line = reader.readLine()) != null) {
        context.heartbeat(currentLine);
        processLine(line);
        currentLine++;
      }
    } catch (ActivityCompletionException e) {
      cleanupResources();
      throw e;
    } catch (IOException e) {
      throw Activity.wrap(e);
    }
  }

  protected void processLine(String line) {}

  protected void cleanupResources() {}
}
// @@@SNIPEND
