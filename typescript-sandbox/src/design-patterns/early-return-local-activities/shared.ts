export const TASK_QUEUE = 'early-return-local-activities';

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
