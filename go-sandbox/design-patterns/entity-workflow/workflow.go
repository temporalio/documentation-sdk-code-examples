package entityworkflow

// @@@SNIPSTART go-pattern-entity-workflow-workflow
import (
	"errors"
	"time"

	"go.temporal.io/sdk/workflow"
)

type UserState struct {
	Status       string
	Profile      ProfileData
	PendingEmail string
	CreatedAt    time.Time
	UpdatedAt    time.Time
}

type UserAccountInput struct {
	UserID string
	// Nil for the original caller; carries state across Continue-As-New
	State *UserState
}

func UserAccountWorkflow(ctx workflow.Context, input UserAccountInput) error {
	// On Continue-As-New, restore the state carried from the previous run
	var state UserState
	if input.State != nil {
		state = *input.State
	} else {
		state = UserState{
			Status:    "ACTIVE",
			CreatedAt: workflow.Now(ctx),
		}
	}
	deleted := false

	err := workflow.SetUpdateHandler(ctx, "updateProfile", func(ctx workflow.Context, data ProfileData) error {
		if deleted {
			return errors.New("user account is deleted")
		}

		// Update handlers get the Workflow's root context, so set Activity options here
		actCtx := workflow.WithActivityOptions(ctx, workflow.ActivityOptions{
			StartToCloseTimeout: 30 * time.Second,
		})
		if err := workflow.ExecuteActivity(actCtx, ValidateProfile, data).Get(ctx, nil); err != nil {
			return err
		}

		state.Profile = data
		state.UpdatedAt = workflow.Now(ctx)

		return nil
	})
	if err != nil {
		return err
	}

	err = workflow.SetUpdateHandler(ctx, "suspend", func(ctx workflow.Context) error {
		if !deleted && state.Status != "SUSPENDED" {
			state.Status = "SUSPENDED"
			state.UpdatedAt = workflow.Now(ctx)
		}
		return nil
	})
	if err != nil {
		return err
	}

	err = workflow.SetQueryHandler(ctx, "getState", func() (UserState, error) {
		return state, nil
	})
	if err != nil {
		return err
	}

	deleteCh := workflow.GetSignalChannel(ctx, "delete")

	// Block until deleted or Continue-As-New is suggested, and no Update handler
	// is still running. Receiving the delete Signal inside the condition means
	// one that arrives with the Continue-As-New suggestion isn't left behind.
	err = workflow.Await(ctx, func() bool {
		if deleteCh.ReceiveAsync(nil) {
			deleted = true
		}
		return (deleted || workflow.GetInfo(ctx).GetContinueAsNewSuggested()) && workflow.AllHandlersFinished(ctx)
	})
	if err != nil {
		return err
	}

	if deleted {
		state.Status = "DELETED"
		return nil
	}

	// Carry current state forward so it is not reset on the new run
	return workflow.NewContinueAsNewError(ctx, UserAccountWorkflow, UserAccountInput{UserID: input.UserID, State: &state})
}

// @@@SNIPEND
