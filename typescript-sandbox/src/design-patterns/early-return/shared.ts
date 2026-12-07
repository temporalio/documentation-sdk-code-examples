export interface TransactionRequest {
  amount: number;
  currency: string;
}

export interface Transaction {
  id: string;
  status: string;
}
