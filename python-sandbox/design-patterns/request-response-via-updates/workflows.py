# @@@SNIPSTART python-pattern-request-response-via-updates-workflow
from dataclasses import dataclass

from temporalio import workflow

MAX_TASKS = 10


@dataclass
class AssignmentResult:
    assignment_id: str
    task_name: str
    total_tasks: int


@workflow.defn
class TaskWorkflow:
    def __init__(self) -> None:
        self.tasks: list[str] = []

    @workflow.run
    async def run(self) -> None:
        await workflow.wait_condition(lambda: False)

    @workflow.update
    async def assign_task(self, task_name: str) -> AssignmentResult:
        assignment_id = str(workflow.uuid4())
        self.tasks.append(task_name)
        return AssignmentResult(
            assignment_id=assignment_id,
            task_name=task_name,
            total_tasks=len(self.tasks),
        )

    @assign_task.validator
    def validate_assign_task(self, task_name: str) -> None:
        if len(self.tasks) >= MAX_TASKS:
            raise ValueError("Task limit reached")

    @workflow.query
    def get_tasks(self) -> list[str]:
        return list(self.tasks)
# @@@SNIPEND
