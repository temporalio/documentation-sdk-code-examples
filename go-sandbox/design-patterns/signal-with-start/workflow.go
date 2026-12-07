package signalwithstart

// @@@SNIPSTART go-pattern-signal-with-start-workflow
import "go.temporal.io/sdk/workflow"

type AddItemSignal struct {
	ItemID    string
	ProductID string
	Quantity  int
}

type CartItem struct {
	ProductID string
	Quantity  int
}

func ShoppingCartWorkflow(ctx workflow.Context) error {
	processedItems := make(map[string]bool)
	var items []CartItem

	// Queries return the cart's contents, because Signals don't return values
	err := workflow.SetQueryHandler(ctx, "items", func() ([]CartItem, error) {
		return items, nil
	})
	if err != nil {
		return err
	}

	addItemCh := workflow.GetSignalChannel(ctx, "addItem")
	workflow.Go(ctx, func(ctx workflow.Context) {
		for {
			var sig AddItemSignal
			addItemCh.Receive(ctx, &sig)
			if processedItems[sig.ItemID] {
				continue // Idempotency: ignore duplicate signals
			}
			processedItems[sig.ItemID] = true
			items = append(items, CartItem{ProductID: sig.ProductID, Quantity: sig.Quantity})
		}
	})

	return workflow.Await(ctx, func() bool { return false }) // Run forever (entity workflow)
}

// @@@SNIPEND
