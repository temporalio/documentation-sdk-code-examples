// @@@SNIPSTART typescript-pattern-child-workflows-fire-and-forget
import { startChild, ParentClosePolicy } from '@temporalio/workflow';
import { longRunningChildWorkflow } from './child-workflows';

export async function fireAndForgetParentWorkflow(data: string): Promise<void> {
  // Start child with ABANDON policy - child survives parent completion
  await startChild(longRunningChildWorkflow, {
    args: [data],
    parentClosePolicy: ParentClosePolicy.ABANDON,
  });

  // startChild resolves once the child has started
  // Parent completes, child continues independently
}
// @@@SNIPEND
