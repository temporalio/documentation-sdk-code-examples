import type { Record } from './shared';

// The size of the sample data source.
export const TOTAL_RECORDS = 250;

// IDs sort in record order.
const recordId = (n: number) => `record-${String(n).padStart(4, '0')}`;

// Returns up to size records that come after cursor. An empty cursor starts from the beginning.
export async function fetchBatch(cursor: string, size: number): Promise<Record[]> {
  const batch: Record[] = [];
  for (let n = 1; n <= TOTAL_RECORDS && batch.length < size; n++) {
    const id = recordId(n);
    if (id > cursor) batch.push({ id });
  }
  return batch;
}

// Handles one record.
export async function process(_record: Record): Promise<void> {}
