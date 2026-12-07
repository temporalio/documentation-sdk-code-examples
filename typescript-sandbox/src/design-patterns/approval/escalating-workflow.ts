// @@@SNIPSTART typescript-pattern-approval-escalation
import * as wf from '@temporalio/workflow';
import type * as activities from './activities';
import { ApprovalData } from './types';

const { sendEscalationEmail } = wf.proxyActivities<typeof activities>({
  startToCloseTimeout: '10 seconds',
});

export const submitApprovalSignal = wf.defineSignal<[ApprovalData]>('submitApproval');

export async function escalatingApprovalWorkflow(requestId: string, initialTimeoutMs: number): Promise<string> {
  let approvalData: ApprovalData | undefined;
  let escalated = false;

  wf.setHandler(submitApprovalSignal, (data: ApprovalData) => {
    approvalData = data;
  });

  // Wait for the first approval within the initial timeout
  let received = await wf.condition(() => approvalData !== undefined, initialTimeoutMs);

  if (!received) {
    // No response in time: escalate to a manager, then wait longer
    escalated = true;
    await sendEscalationEmail();

    // Extended wait for the escalated approval
    received = await wf.condition(() => approvalData !== undefined, '24 hours');

    if (!received) {
      return 'Escalation timeout - auto-rejected';
    }
  }

  const { decision, approver } = approvalData!;
  const escalationNote = escalated ? ' (escalated)' : '';

  return `${decision} by ${approver}${escalationNote}`;
}
// @@@SNIPEND
