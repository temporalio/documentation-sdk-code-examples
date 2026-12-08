export const DEFAULT_TASK_QUEUE = 'FileProcessing';

// @@@SNIPSTART typescript-pattern-worker-specific-taskqueue-result
export interface TaskQueueFileNamePair {
  hostTaskQueue: string;
  fileName: string;
}
// @@@SNIPEND
