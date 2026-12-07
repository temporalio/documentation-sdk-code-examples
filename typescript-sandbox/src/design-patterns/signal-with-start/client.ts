// @@@SNIPSTART typescript-pattern-signal-with-start-client
import { Client } from '@temporalio/client';
import { addItemSignal, shoppingCartWorkflow } from './workflows';

export async function addItem(client: Client, cartId: string, itemId: string, productId: string, quantity: number) {
  // Atomically start workflow (if needed) and deliver signal
  await client.workflow.signalWithStart(shoppingCartWorkflow, {
    workflowId: `cart-${cartId}`,
    taskQueue: 'carts',
    signal: addItemSignal,
    signalArgs: [itemId, productId, quantity],
  });
}
// @@@SNIPEND
