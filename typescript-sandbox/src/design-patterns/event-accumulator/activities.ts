import type { OrderItem } from './shared';

// Processes one accumulated batch.
export async function processItems(bucketKey: string, items: OrderItem[]): Promise<string> {
  return `Order ${bucketKey}: ${items.length} items fulfilled`;
}
