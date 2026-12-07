import { externalService } from '../external-service';

// Checks the service once and returns its current status.
export async function doPoll(): Promise<string> {
  return externalService.checkStatus();
}
