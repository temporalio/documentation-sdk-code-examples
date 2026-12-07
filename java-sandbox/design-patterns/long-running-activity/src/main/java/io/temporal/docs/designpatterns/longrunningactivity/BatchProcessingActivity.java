package io.temporal.docs.designpatterns.longrunningactivity;

import io.temporal.activity.ActivityInterface;
import java.util.List;

@ActivityInterface
public interface BatchProcessingActivity {
  BatchResult processBatch(List<String> itemIds);
}
