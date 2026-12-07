import pytest
import pytest_asyncio
from temporalio.testing import WorkflowEnvironment
from temporalio.worker import Worker

from client import add_item
from workflows import CartItem, ShoppingCartWorkflow


@pytest_asyncio.fixture(scope="module", loop_scope="module")
async def client():
    async with await WorkflowEnvironment.start_local() as env:
        async with Worker(env.client, task_queue="carts", workflows=[ShoppingCartWorkflow]):
            yield env.client


@pytest.mark.asyncio(loop_scope="module")
async def test_first_item_starts_the_cart_and_later_items_reuse_it(client):
    await add_item(client, "py-1", "item-1", "apple", 2)
    handle = client.get_workflow_handle_for(ShoppingCartWorkflow.run, "cart-py-1")
    first_run = (await handle.describe()).run_id

    await add_item(client, "py-1", "item-2", "pear", 1)

    assert (await handle.describe()).run_id == first_run
    assert await handle.query(ShoppingCartWorkflow.get_items) == [
        CartItem(product_id="apple", quantity=2),
        CartItem(product_id="pear", quantity=1),
    ]


@pytest.mark.asyncio(loop_scope="module")
async def test_duplicate_item_id_is_ignored(client):
    await add_item(client, "py-2", "item-1", "apple", 2)
    await add_item(client, "py-2", "item-1", "apple", 2)

    handle = client.get_workflow_handle_for(ShoppingCartWorkflow.run, "cart-py-2")
    assert await handle.query(ShoppingCartWorkflow.get_items) == [
        CartItem(product_id="apple", quantity=2)
    ]
