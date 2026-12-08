export const TASK_QUEUE = 'mapreduce-tree';
export const RESULT_SIGNAL = 'nodeResult';
// A Node with this many records or fewer starts one Leaf per record.
export const LEAF_THRESHOLD = 5;
// Fail the tree if it grows deeper than this.
export const MAX_DEPTH = 10;
