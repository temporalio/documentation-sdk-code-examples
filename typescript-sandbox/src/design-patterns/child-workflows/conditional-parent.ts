// @@@SNIPSTART typescript-pattern-child-workflows-conditional
import { executeChild } from '@temporalio/workflow';
import { approvalWorkflow, fulfillmentWorkflow, Order } from './child-workflows';

export async function conditionalParentWorkflow(order: Order): Promise<string> {
  if (order.requiresApproval) {
    const approved = await executeChild(approvalWorkflow, {
      args: [order],
    });

    if (!approved) {
      return 'Order rejected';
    }
  }

  return await executeChild(fulfillmentWorkflow, {
    args: [order],
  });
}
// @@@SNIPEND
