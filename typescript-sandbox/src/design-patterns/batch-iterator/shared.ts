export const TASK_QUEUE = 'batch-iterator';
// Records per Workflow run. Each record adds history events, so the page size
// bounds the history of every run.
export const PAGE_SIZE = 100;

// One item in the record set. Named DataRecord so it doesn't shadow TypeScript's built-in Record type.
export interface DataRecord {
  id: string;
}
