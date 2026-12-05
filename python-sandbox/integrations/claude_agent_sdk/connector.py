import dataclasses
import os

from claude_agent_sdk import Transport
from temporalio import activity
from temporalio.claude_agent_sdk import ConnectActivityInput, SubprocessConnector


# @@@SNIPSTART python-claude-agent-sdk-custom-connector
class WorkspaceConnector:
    def __init__(self, root: str) -> None:
        self.root = root
        self.subprocess = SubprocessConnector()

    async def connect(self, request: ConnectActivityInput) -> Transport:
        workspace = os.path.join(self.root, str(activity.info().workflow_id))
        os.makedirs(workspace, exist_ok=True)

        return await self.subprocess.connect(
            dataclasses.replace(request, cwd=workspace)
        )


# @@@SNIPEND
