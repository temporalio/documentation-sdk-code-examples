// @@@SNIPSTART typescript-pattern-entity-workflow-workflow
import {
  condition,
  allHandlersFinished,
  defineUpdate,
  defineSignal,
  defineQuery,
  setHandler,
  continueAsNew,
  ApplicationFailure,
  workflowInfo,
  proxyActivities,
} from '@temporalio/workflow';
import type * as activities from './activities';
import type { ProfileData } from './shared';

const { validateProfile } = proxyActivities<typeof activities>({
  startToCloseTimeout: '30s',
});

export interface UserState {
  status: string;
  profile?: ProfileData;
  pendingEmail?: string;
  createdAt: number;
  updatedAt: number;
}

export interface UserAccountInput {
  userId: string;
  // Unset for the original caller; carries state across Continue-As-New
  state?: UserState;
}

export const updateProfileUpdate = defineUpdate<void, [ProfileData]>('updateProfile');
export const suspendSignal = defineSignal('suspend');
export const deleteSignal = defineSignal('delete');
export const getStateQuery = defineQuery<UserState>('getState');

export async function userAccountWorkflow(input: UserAccountInput): Promise<void> {
  // On Continue-As-New, restore the state carried from the previous run
  const state: UserState = input.state ?? {
    status: 'ACTIVE',
    createdAt: Date.now(),
    updatedAt: Date.now(),
  };

  let deleted = false;

  setHandler(updateProfileUpdate, async (data: ProfileData) => {
    if (deleted) {
      // ApplicationFailure fails the Update. Other errors fail the Workflow Task.
      throw ApplicationFailure.nonRetryable('User account is deleted');
    }

    await validateProfile(data);

    state.profile = data;
    state.updatedAt = Date.now();
  });

  setHandler(suspendSignal, () => {
    if (!deleted && state.status !== 'SUSPENDED') {
      state.status = 'SUSPENDED';
      state.updatedAt = Date.now();
    }
  });

  setHandler(deleteSignal, () => {
    deleted = true;
  });

  setHandler(getStateQuery, () => state);

  // Block until deleted or Continue-As-New is suggested
  await condition(() => deleted || workflowInfo().continueAsNewSuggested);

  // Let in-flight handlers finish before completing or continuing
  await condition(allHandlersFinished);

  if (!deleted) {
    // Carry current state forward so it is not reset on the new run
    await continueAsNew<typeof userAccountWorkflow>({ userId: input.userId, state });
  }

  state.status = 'DELETED';
}
// @@@SNIPEND
