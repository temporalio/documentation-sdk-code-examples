# @@@SNIPSTART python-pattern-entity-workflow-workflow
from dataclasses import dataclass
from datetime import datetime, timedelta

from temporalio import workflow
from temporalio.exceptions import ApplicationError

with workflow.unsafe.imports_passed_through():
    from activities import validate_profile
    from shared import ProfileData


@dataclass
class UserState:
    status: str = "ACTIVE"
    profile: ProfileData | None = None
    pending_email: str | None = None
    created_at: datetime | None = None
    updated_at: datetime | None = None


@dataclass
class UserAccountInput:
    user_id: str
    # Unset for the original caller; carries state across Continue-As-New
    state: UserState | None = None


@workflow.defn
class UserAccountWorkflow:
    def __init__(self) -> None:
        self.state = UserState(created_at=workflow.now())
        self.deleted = False

    @workflow.run
    async def run(self, input: UserAccountInput) -> None:
        # On Continue-As-New, restore the state carried from the previous run
        if input.state is not None:
            self.state = input.state

        # Block until deleted or Continue-As-New is suggested
        await workflow.wait_condition(
            lambda: self.deleted or workflow.info().is_continue_as_new_suggested()
        )

        # Let in-flight handlers finish before completing or continuing
        await workflow.wait_condition(workflow.all_handlers_finished)

        if not self.deleted:
            # Carry current state forward so it is not reset on the new run
            workflow.continue_as_new(
                UserAccountInput(user_id=input.user_id, state=self.state)
            )

        self.state.status = "DELETED"

    @workflow.update
    async def update_profile(self, data: ProfileData) -> None:
        if self.deleted:
            # ApplicationError fails the Update. Other exceptions fail the Workflow Task.
            raise ApplicationError("User account is deleted")

        await workflow.execute_activity(
            validate_profile,
            data,
            start_to_close_timeout=timedelta(seconds=30),
        )

        self.state.profile = data
        self.state.updated_at = workflow.now()

    @workflow.update
    async def suspend(self) -> None:
        if not self.deleted and self.state.status != "SUSPENDED":
            self.state.status = "SUSPENDED"
            self.state.updated_at = workflow.now()

    @workflow.update
    async def reactivate(self) -> None:
        if not self.deleted and self.state.status == "SUSPENDED":
            self.state.status = "ACTIVE"
            self.state.updated_at = workflow.now()

    @workflow.signal
    def delete(self) -> None:
        self.deleted = True

    @workflow.query
    def get_state(self) -> UserState:
        return self.state
# @@@SNIPEND
