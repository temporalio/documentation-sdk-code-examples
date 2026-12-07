// One event. orderId is the bucket key and itemId the deduplication key.
export interface OrderItem {
  orderId: string;
  itemId: string;
}
