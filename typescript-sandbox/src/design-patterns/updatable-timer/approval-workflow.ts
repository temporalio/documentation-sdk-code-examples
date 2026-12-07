// @@@SNIPSTART typescript-pattern-updatable-timer-approval
import * as wf from '@temporalio/workflow';

export const approveSignal = wf.defineSignal('approve');
export const getStatusQuery = wf.defineQuery<string>('getStatus');

export async function approvalWorkflow(approvalDeadline: number): Promise<string> {
  let approved = false;
  let status = 'PENDING';

  wf.setHandler(approveSignal, () => {
    approved = true;
  });

  wf.setHandler(getStatusQuery, () => status);

  // Wait for approval or deadline expiration
  const approvedBeforeDeadline = await wf.condition(() => approved, approvalDeadline - Date.now());

  status = approvedBeforeDeadline ? 'APPROVED' : 'REJECTED';
  return status;
}
// @@@SNIPEND
