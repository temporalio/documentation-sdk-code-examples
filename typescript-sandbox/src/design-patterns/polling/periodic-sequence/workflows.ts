// @@@SNIPSTART typescript-pattern-polling-periodic-parent
import { executeChild } from '@temporalio/workflow';
import { pollingChildWorkflow } from './polling-child-workflow';

export async function periodicPollingWorkflow(): Promise<string> {
  return await executeChild(pollingChildWorkflow, {
    args: [5],
    workflowId: 'ChildWorkflowPoll',
  });
}
// @@@SNIPEND

// The Worker needs the Child Workflow in the same bundle.
export { pollingChildWorkflow };
