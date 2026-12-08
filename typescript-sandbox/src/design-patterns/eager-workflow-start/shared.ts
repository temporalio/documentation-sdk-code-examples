export const TASK_QUEUE = 'eager-workflow-start';

export interface TransactionRequest {
  amount: number;
  currency: string;
}

export interface Transaction {
  id: string;
  amount: number;
  currency: string;
  status: string;
}
