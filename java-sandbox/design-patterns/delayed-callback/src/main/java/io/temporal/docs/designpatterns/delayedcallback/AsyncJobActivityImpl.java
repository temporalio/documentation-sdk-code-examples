package io.temporal.docs.designpatterns.delayedcallback;

// @@@SNIPSTART java-pattern-delayed-callback-async-completion
import io.temporal.activity.Activity;
import io.temporal.activity.ActivityExecutionContext;

public class AsyncJobActivityImpl implements AsyncJobActivity {
  @Override
  public String submitJob(Shared.JobInput input) {
    ActivityExecutionContext context = Activity.getExecutionContext();

    // Get the task token — this is the claim ticket
    byte[] taskToken = context.getTaskToken();

    // Submit to external system, persisting the task token so the callback can retrieve it
    String jobId = ExternalService.submit(input.payload(), taskToken);
    System.out.println("Job " + jobId + " submitted; waiting for async callback");

    // Tell Temporal not to mark the activity complete yet
    context.doNotCompleteOnReturn();
    return null; // ignored
  }
}

// In your callback handler, with an ActivityCompletionClient from
// workflowClient.newActivityCompletionClient():
// completionClient.complete(taskToken, result);
// @@@SNIPEND
