// A stand-in for the external service the polling examples check. It reports
// PENDING until a set number of checks, then COMPLETED.
export class ExternalService {
  calls = 0;
  completeAfter = 3;

  // Starts counting again and completes on the completeAfter-th check.
  reset(completeAfter: number): void {
    this.calls = 0;
    this.completeAfter = completeAfter;
  }

  async checkStatus(): Promise<string> {
    this.calls++;
    return this.calls >= this.completeAfter ? 'COMPLETED' : 'PENDING';
  }
}

// The instance the polling Activities check.
export const externalService = new ExternalService();
