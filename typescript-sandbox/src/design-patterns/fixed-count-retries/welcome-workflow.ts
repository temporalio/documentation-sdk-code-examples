import * as wf from '@temporalio/workflow';
import type * as activities from './activities';

// @@@SNIPSTART typescript-pattern-fixed-count-retries-disabled
const { sendWelcomeEmail } = wf.proxyActivities<typeof activities>({
  startToCloseTimeout: '10s',
  retry: { maximumAttempts: 1 },
});
// @@@SNIPEND

// Sends one welcome email and never retries it.
export async function welcomeWorkflow(userId: string): Promise<string> {
  return await sendWelcomeEmail(userId);
}
