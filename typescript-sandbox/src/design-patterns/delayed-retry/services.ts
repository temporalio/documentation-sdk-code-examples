// A stand-in for the downstream service: fails a set number of times, then succeeds.
class DownstreamService {
  failures = 0;
  calls = 0;

  async call(input: string): Promise<string> {
    this.calls++;
    if (this.calls <= this.failures) throw new Error('service unavailable');
    return `processed ${input}`;
  }
}

export const downstreamService = new DownstreamService();

// Makes the downstream service fail the next n calls.
export function setDownstreamFailures(n: number): void {
  downstreamService.failures = n;
  downstreamService.calls = 0;
}
