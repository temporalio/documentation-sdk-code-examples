// @@@SNIPSTART typescript-pattern-mapreduce-tree-workflow
import {
  ApplicationFailure,
  condition,
  defineSignal,
  ParentClosePolicy,
  getExternalWorkflowHandle,
  proxyActivities,
  setHandler,
  startChild,
  workflowInfo,
} from '@temporalio/workflow';
import type * as activities from './activities';
import { TASK_QUEUE, LEAF_THRESHOLD, MAX_DEPTH, RESULT_SIGNAL } from './shared';

const { processLeaf } = proxyActivities<typeof activities>({
  startToCloseTimeout: '30 seconds',
});

interface ResultPayload {
  id: string;
  results: string[];
}

export const resultSignal = defineSignal<[ResultPayload]>(RESULT_SIGNAL);

export async function leafWorkflow(record: string, parentWorkflowId: string): Promise<void> {
  const result = await processLeaf(record);
  // Signal result back to parent node.
  const parent = getExternalWorkflowHandle(parentWorkflowId);
  await parent.signal(resultSignal, { id: record, results: [result] });
}

export async function nodeWorkflow(
  records: string[],
  depth: number = 0,
  parentWorkflowId: string = '',
): Promise<string[]> {
  if (depth > MAX_DEPTH) {
    // An ApplicationFailure fails the Workflow. Other errors fail the Workflow Task,
    // which retries without end.
    throw ApplicationFailure.nonRetryable(`Tree depth exceeded ${MAX_DEPTH}`);
  }

  const myId = workflowInfo().workflowId;
  const collectedResults: string[] = [];
  let received = 0;
  let expected = 0;

  // A child completes after its Signal reaches this Node, and this Node can close as
  // soon as the last Signal arrives. Abandon children so closing doesn't terminate them.

  setHandler(resultSignal, (payload: ResultPayload) => {
    collectedResults.push(...payload.results);
    received++;
  });

  if (records.length <= LEAF_THRESHOLD) {
    // Start one leaf per record.
    expected = records.length;
    for (const record of records) {
      void startChild(leafWorkflow, {
        args: [record, myId],
        workflowId: `${myId}/leaf-${record}`,
        taskQueue: TASK_QUEUE,
        parentClosePolicy: ParentClosePolicy.ABANDON,
      });
    }
  } else {
    // Split and recurse.
    const mid = Math.floor(records.length / 2);
    const chunks = [records.slice(0, mid), records.slice(mid)];
    expected = chunks.length;
    for (let i = 0; i < chunks.length; i++) {
      void startChild(nodeWorkflow, {
        args: [chunks[i], depth + 1, myId],
        workflowId: `${myId}/node-d${depth + 1}-${i}`,
        taskQueue: TASK_QUEUE,
        parentClosePolicy: ParentClosePolicy.ABANDON,
      });
    }
  }

  // Wait until all expected signals have arrived.
  await condition(() => received >= expected);

  // Signal aggregated results up to parent (if this is not the root).
  if (parentWorkflowId) {
    const parent = getExternalWorkflowHandle(parentWorkflowId);
    await parent.signal(resultSignal, { id: myId, results: collectedResults });
  }

  return collectedResults;
}
// @@@SNIPEND
