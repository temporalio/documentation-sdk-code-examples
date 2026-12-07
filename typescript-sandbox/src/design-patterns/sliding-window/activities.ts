import { log } from '@temporalio/activity';

/** Processes one record. Make it idempotent: it can run more than once. */
export async function processRecord(recordId: string): Promise<void> {
  log.info(`Processing ${recordId}`);
}
