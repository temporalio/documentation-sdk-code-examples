TASK_QUEUE = "fanout-child-workflows"
# Records per child Workflow. Stay well under the 2,000 in-flight Activity limit.
CHUNK_SIZE = 500
