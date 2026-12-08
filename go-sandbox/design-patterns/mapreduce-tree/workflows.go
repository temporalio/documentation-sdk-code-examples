package mapreducetree

// @@@SNIPSTART go-pattern-mapreduce-tree-workflow
import (
	"fmt"
	"time"

	enums "go.temporal.io/api/enums/v1"
	"go.temporal.io/sdk/workflow"
)

// ResultSignal and ResultPayload are declared in shared.go.

func LeafWorkflow(ctx workflow.Context, record string, parentWorkflowID string) error {
	ao := workflow.ActivityOptions{StartToCloseTimeout: 30 * time.Second}
	ctx = workflow.WithActivityOptions(ctx, ao)

	var result string
	if err := workflow.ExecuteActivity(ctx, ProcessLeaf, record).Get(ctx, &result); err != nil {
		return err
	}

	payload := ResultPayload{ID: record, Results: []string{result}}
	return workflow.SignalExternalWorkflow(ctx, parentWorkflowID, "", ResultSignal, payload).Get(ctx, nil)
}

func NodeWorkflow(ctx workflow.Context, records []string, depth int, parentWorkflowID string) ([]string, error) {
	if depth > MaxDepth {
		return nil, fmt.Errorf("tree depth exceeded %d", MaxDepth)
	}

	myID := workflow.GetInfo(ctx).WorkflowExecution.ID
	resultCh := workflow.GetSignalChannel(ctx, ResultSignal)

	var collected []string
	expected := 0

	// A child completes after its Signal reaches this Node, and this Node can close as
	// soon as the last Signal arrives. Abandon children so closing doesn't terminate them.

	if len(records) <= LeafThreshold {
		expected = len(records)
		for _, record := range records {
			cwo := workflow.ChildWorkflowOptions{
				WorkflowID:        myID + "/leaf-" + record,
				TaskQueue:         TaskQueue,
				ParentClosePolicy: enums.PARENT_CLOSE_POLICY_ABANDON,
			}
			workflow.ExecuteChildWorkflow(workflow.WithChildOptions(ctx, cwo), LeafWorkflow, record, myID)
		}
	} else {
		mid := len(records) / 2
		chunks := [][]string{records[:mid], records[mid:]}
		expected = len(chunks)
		for i, chunk := range chunks {
			cwo := workflow.ChildWorkflowOptions{
				WorkflowID:        fmt.Sprintf("%s/node-d%d-%d", myID, depth+1, i),
				TaskQueue:         TaskQueue,
				ParentClosePolicy: enums.PARENT_CLOSE_POLICY_ABANDON,
			}
			workflow.ExecuteChildWorkflow(workflow.WithChildOptions(ctx, cwo), NodeWorkflow, chunk, depth+1, myID)
		}
	}

	for i := 0; i < expected; i++ {
		var payload ResultPayload
		resultCh.Receive(ctx, &payload)
		collected = append(collected, payload.Results...)
	}

	if parentWorkflowID != "" {
		payload := ResultPayload{ID: myID, Results: collected}
		if err := workflow.SignalExternalWorkflow(ctx, parentWorkflowID, "", ResultSignal, payload).Get(ctx, nil); err != nil {
			return collected, err
		}
	}

	return collected, nil
}

// @@@SNIPEND
