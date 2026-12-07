// @@@SNIPSTART typescript-pattern-approval-workflow
import type { Duration } from '@temporalio/common';
import * as wf from '@temporalio/workflow';
import { ApprovalData } from './types';

export const submitApprovalSignal = wf.defineSignal<[ApprovalData]>('submitApproval');
export const getStatusQuery = wf.defineQuery<string>('getStatus');

export async function approvalWorkflow(
  requestId: string,
  timeout: Duration, // ms or Duration string, like '1 hour'
): Promise<string> {
  let approvalData: ApprovalData | undefined;
  let status = 'PENDING';

  // Signal handler: an external approver submits the decision
  wf.setHandler(submitApprovalSignal, (data: ApprovalData) => {
    approvalData = data;
  });

  // Query handler: read current status without mutating state
  wf.setHandler(getStatusQuery, () => status);

  // Block until the Signal sets approvalData, or time out (returns false)
  const approved = await wf.condition(() => approvalData !== undefined, timeout);

  if (approved) {
    status = approvalData!.decision;
    return `Request ${requestId} ${status} by ${approvalData!.approver}`;
  } else {
    status = 'TIMEOUT';
    return `Request ${requestId} timed out`;
  }
}
// @@@SNIPEND
