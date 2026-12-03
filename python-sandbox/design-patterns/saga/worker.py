import asyncio
import logging

from temporalio.client import Client
from temporalio.envconfig import ClientConfig
from temporalio.worker import Worker

from activities import (
    add_address,
    add_bank_account,
    add_client,
    clear_postal_addresses,
    create_account,
    disconnect_bank_accounts,
    remove_client,
)
from shared import TASK_QUEUE
from workflows import OpenAccountWorkflow


async def main() -> None:
    # Show Activity log lines, including the compensations, in the Worker output.
    logging.basicConfig(level=logging.INFO)

    # Load connection settings from the environment configuration
    # (TEMPORAL_ADDRESS, TEMPORAL_PROFILE, or the TOML config file), and fall
    # back to a local dev server when nothing is configured.
    connect_config = ClientConfig.load_client_connect_config()
    connect_config.setdefault("target_host", "localhost:7233")
    client = await Client.connect(**connect_config)

    worker = Worker(
        client,
        task_queue=TASK_QUEUE,
        workflows=[OpenAccountWorkflow],
        activities=[
            create_account,
            add_address,
            add_client,
            add_bank_account,
            clear_postal_addresses,
            remove_client,
            disconnect_bank_accounts,
        ],
    )
    await worker.run()


if __name__ == "__main__":
    asyncio.run(main())
