# Test support for test_sdk_sandbox.py, not part of the sample: a Workflow that
# imports a module without passing it through, so the sandbox loads it again
# inside the sandbox. WARN_ON_UNINTENTIONAL_PASSTHROUGH warns about that import.
from temporalio import workflow

from sdk_sandbox import unrestricted_block


@workflow.defn
class UnintentionalImportWorkflow:
    @workflow.run
    async def run(self, name: str) -> str:
        return f"Hello, {name}! ({unrestricted_block.__name__})"
