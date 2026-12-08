export const TASK_QUEUE = 'local-activities';

export interface TransactionRequest {
  id: string;
  amount: number;
}

export interface Transaction {
  id: string;
  amount: number;
  status: string;
}
