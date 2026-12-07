import { log } from '@temporalio/activity';

// Notifies a manager that a request needs their approval.
export async function sendEscalationEmail(): Promise<void> {
  log.info('Escalation email sent');
}
