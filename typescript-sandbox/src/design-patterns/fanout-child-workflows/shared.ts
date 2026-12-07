export const TASK_QUEUE = 'fanout-child-workflows';
// Records per child Workflow. Stay well under the 2,000 in-flight Activity limit.
export const CHUNK_SIZE = 500;
