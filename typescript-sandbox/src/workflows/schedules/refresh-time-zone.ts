import { Client } from '@temporalio/client';
import { runWithClient } from './connect';

// @@@SNIPSTART typescript-schedules-refresh-time-zone
export async function refreshScheduleTimeZone(client: Client): Promise<void> {
  const handle = client.schedule.getHandle('sample-schedule');

  // Return the Schedule unchanged to apply the current time zone rules.
  await handle.update((schedule) => schedule);
}
// @@@SNIPEND

if (require.main === module) {
  void runWithClient(refreshScheduleTimeZone);
}
