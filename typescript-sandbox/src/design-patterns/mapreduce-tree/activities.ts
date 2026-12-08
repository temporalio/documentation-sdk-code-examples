/** Processes one record and returns its result. */
export async function processLeaf(record: string): Promise<string> {
  return `processed-${record}`;
}
