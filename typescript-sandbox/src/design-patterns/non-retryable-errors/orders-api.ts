// The base URL of the orders HTTP API the Activities call.
export let ORDERS_API = process.env.ORDERS_API ?? 'http://localhost:8080';

export function setOrdersApi(url: string): void {
  ORDERS_API = url;
}
