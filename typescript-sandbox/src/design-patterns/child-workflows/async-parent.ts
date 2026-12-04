// @@@SNIPSTART typescript-pattern-child-workflows-async
import { startChild, ParentClosePolicy } from '@temporalio/workflow';
import { childWorkflow } from './child-workflows';

export async function asyncParentWorkflow(input: string): Promise<string> {
  const childHandle = await startChild(childWorkflow, {
    args: [input],
    parentClosePolicy: ParentClosePolicy.ABANDON,
  });

  return childHandle.workflowId;
}
// @@@SNIPEND
