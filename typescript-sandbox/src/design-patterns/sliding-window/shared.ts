export const TASK_QUEUE = 'sliding-window';
export const COMPLETION_SIGNAL = 'recordCompleted';
// Concurrent child Workflows. Each in-flight child counts toward the parent's
// 2,000 pending-actions limit.
export const WINDOW_SIZE = 50;

export interface SlidingWindowInput {
  recordIds: string[];
  windowSize?: number;
  // The next record to start a child for.
  startIndex?: number;
  // Records completed across all runs.
  totalProcessed?: number;
  // Children started by earlier runs that haven't signaled yet.
  active?: number;
}
