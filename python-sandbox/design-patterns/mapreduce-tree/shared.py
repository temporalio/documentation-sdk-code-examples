from dataclasses import dataclass

TASK_QUEUE = "mapreduce-tree"
RESULT_SIGNAL = "nodeResult"
# A Node with this many records or fewer starts one Leaf per record.
LEAF_THRESHOLD = 5
# Fail the tree if it grows deeper than this.
MAX_DEPTH = 10


@dataclass
class ResultPayload:
    id: str
    results: list[str]
