// @@@SNIPSTART typescript-pattern-child-workflows-sync
import { executeChild } from '@temporalio/workflow';
import { childWorkflow } from './child-workflows';

export async function parentWorkflow(input: string): Promise<string> {
  // Synchronous call - awaits until child completes
  const result = await executeChild(childWorkflow, {
    args: [input],
  });

  return `Parent received: ${result}`;
}
// @@@SNIPEND
