// Package signalwithstart holds the examples for the Signal with Start design
// pattern page on docs.temporal.io.
package signalwithstart

// @@@SNIPSTART go-pattern-signal-with-start-client
import (
	"context"

	"go.temporal.io/sdk/client"
)

func AddItem(ctx context.Context, c client.Client, cartID, itemID, productID string, quantity int) error {
	opts := client.StartWorkflowOptions{
		TaskQueue: "carts",
	}

	// Atomically start workflow (if needed) and deliver signal
	sig := AddItemSignal{ItemID: itemID, ProductID: productID, Quantity: quantity}
	_, err := c.SignalWithStartWorkflow(ctx, "cart-"+cartID, "addItem", sig, opts, ShoppingCartWorkflow)
	return err
}

// @@@SNIPEND
