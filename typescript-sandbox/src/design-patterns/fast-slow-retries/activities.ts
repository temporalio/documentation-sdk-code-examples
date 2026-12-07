// Calls a downstream system that sometimes has brief errors and sometimes long outages.
export async function callDownstream(request: string): Promise<string> {
  return `Handled ${request}`;
}
