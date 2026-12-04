// @@@SNIPSTART typescript-pattern-child-workflows-parallel
import { executeChild } from '@temporalio/workflow';
import { childWorkflow } from './child-workflows';

export async function parallelParentWorkflow(items: string[]): Promise<string> {
  // Start all children concurrently using Promise.all
  const results = await Promise.all(
    items.map((item) =>
      executeChild(childWorkflow, {
        args: [item],
      }),
    ),
  );

  return results.join(', ');
}
// @@@SNIPEND
