// Package delayedcallback holds the examples for the Delayed Callback design
// pattern page on docs.temporal.io.
package delayedcallback

const (
	TaskQueue  = "delayed-callback"
	SignalName = "payment_received"
)

type OrderInput struct {
	OrderID string  `json:"orderId"`
	Amount  float64 `json:"amount"`
}

// PaymentPayload is the body of the inbound payment webhook.
type PaymentPayload struct {
	PaymentID string  `json:"paymentId"`
	Amount    float64 `json:"amount"`
}

type CallbackInput struct {
	CallbackURL  string `json:"callbackUrl"`
	Data         string `json:"data"`
	DelaySeconds int    `json:"delaySeconds"`
}

type JobInput struct {
	Payload string `json:"payload"`
}
