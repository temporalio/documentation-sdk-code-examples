// A stand-in for the downstream service: fails a set number of times, then succeeds.
class DownstreamService {
  failures = 0;
  calls = 0;

  async call(endpoint: string): Promise<{ data: string }> {
    this.calls++;
    if (this.calls <= this.failures) throw new Error(`${endpoint} unavailable`);
    return { data: `response from ${endpoint}` };
  }
}

export const downstream = new DownstreamService();

// Makes the downstream service fail the next n calls.
export function setDownstreamFailures(n: number): void {
  downstream.failures = n;
  downstream.calls = 0;
}
