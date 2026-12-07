import * as wf from '@temporalio/workflow';

// The Workflow the first example starts with a delay.
export async function delayedStartWorkflow(): Promise<string> {
  return 'started';
}

// @@@SNIPSTART typescript-pattern-delayed-start-notification-workflow
export async function notificationWorkflow(message: string): Promise<void> {
  wf.log.info(`Sending notification: ${message}`);
}
// @@@SNIPEND

// @@@SNIPSTART typescript-pattern-delayed-start-cancellable
const cancelSignal = wf.defineSignal('cancel');
const getStatusQuery = wf.defineQuery<string>('getStatus');

export async function delayedOrderWorkflow(orderId: string): Promise<void> {
  let cancelled = false;
  let status = 'SCHEDULED';

  wf.setHandler(cancelSignal, () => {
    cancelled = true;
  });

  wf.setHandler(getStatusQuery, () => status);

  if (cancelled) {
    status = 'CANCELLED';
    return;
  }

  status = 'PROCESSING';
  // Process order logic
  status = 'COMPLETED';
}
// @@@SNIPEND
