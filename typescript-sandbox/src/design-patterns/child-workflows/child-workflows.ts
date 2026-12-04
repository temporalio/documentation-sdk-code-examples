import { sleep } from '@temporalio/workflow';

export interface Order {
  id: string;
  requiresApproval: boolean;
  amount: number;
}

// ApprovalWorkflow approves orders up to this amount.
export const APPROVAL_LIMIT = 1000;

export async function childWorkflow(input: string): Promise<string> {
  return `processed ${input}`;
}

// Keeps running after its parent completes.
export async function longRunningChildWorkflow(data: string): Promise<string> {
  await sleep('1 hour');
  return `finished ${data}`;
}

export async function approvalWorkflow(order: Order): Promise<boolean> {
  return order.amount <= APPROVAL_LIMIT;
}

export async function fulfillmentWorkflow(order: Order): Promise<string> {
  return `Order ${order.id} fulfilled`;
}
