package earlyreturn

// @@@SNIPSTART go-pattern-early-return-client
import (
	"context"
	"fmt"

	enumspb "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/client"
)

func StartTransaction(ctx context.Context, c client.Client, txRequest TransactionRequest, workflowID string) (Transaction, error) {
	startOp := c.NewWithStartWorkflowOperation(
		client.StartWorkflowOptions{
			ID:                       workflowID,
			TaskQueue:                TaskQueue,
			WorkflowIDConflictPolicy: enumspb.WORKFLOW_ID_CONFLICT_POLICY_FAIL,
		},
		Workflow,
		txRequest,
	)

	updateHandle, err := c.UpdateWithStartWorkflow(ctx,
		client.UpdateWithStartWorkflowOptions{
			StartWorkflowOperation: startOp,
			UpdateOptions: client.UpdateWorkflowOptions{
				UpdateName:   UpdateName,
				WaitForStage: client.WorkflowUpdateStageCompleted,
			},
		},
	)
	if err != nil {
		return Transaction{}, err
	}

	// Get initialization result immediately
	var tx Transaction
	err = updateHandle.Get(ctx, &tx)
	if err != nil {
		return Transaction{}, err
	}

	// Use transaction ID immediately while workflow continues
	fmt.Printf("Transaction initialized: %s\n", tx.ID)
	return tx, nil
}

// @@@SNIPEND
