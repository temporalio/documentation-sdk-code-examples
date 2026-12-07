import { ApplicationFailure } from '@temporalio/activity';
import type { ProfileData } from './shared';

// Rejects a profile whose email address has no "@".
export async function validateProfile(data: ProfileData): Promise<void> {
  if (!data.email.includes('@')) {
    throw ApplicationFailure.nonRetryable(`invalid email address: ${data.email}`, 'InvalidProfile');
  }
}
