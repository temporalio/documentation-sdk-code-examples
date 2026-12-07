import { Client, WorkflowHandle } from '@temporalio/client';
import { TASK_QUEUE, WORKFLOW_ID } from './shared';
import { delayedStartWorkflow, notificationWorkflow } from './workflows';

// @@@SNIPSTART typescript-pattern-delayed-start-client
export async function startDelayedWorkflow(client: Client): Promise<WorkflowHandle> {
  const handle = await client.workflow.start(delayedStartWorkflow, {
    workflowId: WORKFLOW_ID,
    taskQueue: TASK_QUEUE,
    startDelay: '30 seconds',
  });
  // Created now, executes in 30 seconds
  return handle;
}
// @@@SNIPEND

// @@@SNIPSTART typescript-pattern-delayed-start-notification-client
export async function scheduleNotification(client: Client): Promise<WorkflowHandle> {
  const handle = await client.workflow.start(notificationWorkflow, {
    args: ['Your trial expires soon'],
    workflowId: `notification-${Date.now()}`,
    taskQueue: TASK_QUEUE,
    startDelay: '1 hour',
  });
  return handle;
}
// @@@SNIPEND
