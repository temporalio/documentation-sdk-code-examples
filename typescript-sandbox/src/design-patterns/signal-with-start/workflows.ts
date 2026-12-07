// @@@SNIPSTART typescript-pattern-signal-with-start-workflow
import { condition, defineQuery, defineSignal, setHandler } from '@temporalio/workflow';

export interface CartItem {
  productId: string;
  quantity: number;
}

export const addItemSignal = defineSignal<[string, string, number]>('addItem');
// Queries return the cart's contents, because Signals don't return values
export const itemsQuery = defineQuery<CartItem[]>('items');

export async function shoppingCartWorkflow(): Promise<void> {
  const processedItems = new Set<string>();
  const items: CartItem[] = [];

  setHandler(itemsQuery, () => items);
  setHandler(addItemSignal, (itemId: string, productId: string, quantity: number) => {
    if (processedItems.has(itemId)) {
      return; // Idempotency: ignore duplicate signals
    }
    processedItems.add(itemId);
    items.push({ productId, quantity });
  });

  await condition(() => false); // Run forever (entity workflow)
}
// @@@SNIPEND
