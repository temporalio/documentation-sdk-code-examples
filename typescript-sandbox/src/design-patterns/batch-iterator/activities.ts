import { log } from '@temporalio/activity';
import type { DataRecord } from './shared';

// Stands in for a paginated data source, such as a database table or an API.
const RECORDS: DataRecord[] = Array.from({ length: 250 }, (_, i) => ({ id: `record-${i}` }));

/** Returns up to `limit` records, starting at `offset`. */
export async function fetchPage(offset: number, limit: number): Promise<DataRecord[]> {
  return RECORDS.slice(offset, offset + limit);
}

/** Processes one record. Make it idempotent: it can run more than once. */
export async function processRecord(record: DataRecord): Promise<void> {
  log.info(`Processing ${record.id}`);
}
