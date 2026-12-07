import asyncio
from collections import deque
from datetime import timedelta

from temporalio import workflow

with workflow.unsafe.imports_passed_through():
    from activities import process_items
    from shared import OrderItem


# @@@SNIPSTART python-pattern-event-accumulator-workflow
@workflow.defn
class AccumulatorWorkflow:
    def __init__(self) -> None:
        self._unprocessed: deque[OrderItem] = deque()
        self._flush_requested = False

    @workflow.signal(name="add-item")
    async def add_item(self, item: OrderItem) -> None:
        self._unprocessed.append(item)

    @workflow.signal(name="flush")
    async def flush(self) -> None:
        self._flush_requested = True

    @workflow.run
    async def run(
        self,
        bucket_key: str,
        accumulated: list[OrderItem] | None = None,
        seen_keys: list[str] | None = None,
    ) -> str:
        items = list(accumulated or [])
        seen_set = set(seen_keys or [])

        while True:
            # Sliding window: wait for a signal or let the inactivity timer fire
            try:
                await workflow.wait_condition(
                    lambda: bool(self._unprocessed) or self._flush_requested,
                    timeout=timedelta(seconds=10),
                )
                timed_out = False
            except asyncio.TimeoutError:
                timed_out = True

            # Drain and deduplicate the signal queue
            while self._unprocessed:
                item = self._unprocessed.popleft()
                if item.order_id == bucket_key and item.item_id not in seen_set:
                    seen_set.add(item.item_id)
                    items.append(item)

            if timed_out or self._flush_requested:
                result = await workflow.execute_activity(
                    process_items,
                    args=[bucket_key, items],
                    start_to_close_timeout=timedelta(seconds=10),
                )
                if not self._unprocessed:
                    return result
                # More signals arrived after timeout/flush — loop to process them

            if not self._unprocessed and workflow.info().is_continue_as_new_suggested():
                workflow.continue_as_new(args=[bucket_key, items, sorted(seen_set)])
# @@@SNIPEND
