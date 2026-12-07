// @@@SNIPSTART typescript-pattern-approval-multi-level-workflow
import * as wf from '@temporalio/workflow';
import { MultiLevelApprovalData } from './types';

export const submitApprovalSignal = wf.defineSignal<[MultiLevelApprovalData]>('submitApproval');

export async function multiLevelApprovalWorkflow(requestId: string, timeoutPerLevelMs: number): Promise<string> {
  const approvals: MultiLevelApprovalData[] = [];
  const requiredLevels = ['L1', 'L2', 'L3'] as const;

  // Signal handler: collect each level's approval as it arrives
  wf.setHandler(submitApprovalSignal, (data: MultiLevelApprovalData) => {
    approvals.push(data);
  });

  // Require approval at each level in sequence
  for (const level of requiredLevels) {
    // Wait for a Signal carrying this level's approval
    const received = await wf.condition(() => approvals.some((a) => a.level === level), timeoutPerLevelMs);

    if (!received) {
      return `Timeout at ${level}`;
    }

    const approval = approvals.find((a) => a.level === level)!;
    // Stop the chain early if any level rejects
    if (approval.decision === 'REJECTED') {
      return `Rejected at ${level} by ${approval.approver}`;
    }
  }

  return 'Fully approved through all levels';
}
// @@@SNIPEND
