package io.temporal.docs.designpatterns.delayedcallback;

// @@@SNIPSTART java-pattern-delayed-callback-async-completion-interface
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

@ActivityInterface
public interface AsyncJobActivity {
  @ActivityMethod
  String submitJob(Shared.JobInput input);
}
// @@@SNIPEND
