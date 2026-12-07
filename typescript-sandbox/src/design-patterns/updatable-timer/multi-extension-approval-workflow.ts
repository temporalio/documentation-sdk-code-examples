// @@@SNIPSTART typescript-pattern-updatable-timer-multi-extension
import * as wf from '@temporalio/workflow';
import { UpdatableTimer } from './updatable-timer';

export const extendDeadlineSignal = wf.defineSignal<[number]>('extendDeadline');
export const approveSignal = wf.defineSignal('approve');

export async function multiExtensionApprovalWorkflow(initialDeadline: number): Promise<string> {
  let approved = false;
  let rejected = false;
  const timer = new UpdatableTimer(initialDeadline);

  wf.setHandler(extendDeadlineSignal, (newDeadline: number) => {
    if (!approved && !rejected) {
      timer.deadline = newDeadline;
    }
  });

  wf.setHandler(approveSignal, () => {
    approved = true;
  });

  await timer; // Blocks until the timer expires

  if (!approved) {
    rejected = true;
  }
  return rejected ? 'REJECTED' : 'APPROVED';
}
// @@@SNIPEND
