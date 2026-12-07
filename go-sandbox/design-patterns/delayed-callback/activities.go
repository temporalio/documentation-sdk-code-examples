package delayedcallback

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"net/http"
)

func ProcessPayment(ctx context.Context, payment *PaymentPayload) (string, error) {
	return fmt.Sprintf("Payment %s processed for %.2f", payment.PaymentID, payment.Amount), nil
}

// SendWebhookCallback POSTs the data to the callback URL. A failed request
// fails the attempt, so Temporal retries it.
func SendWebhookCallback(ctx context.Context, input CallbackInput) error {
	body, err := json.Marshal(map[string]string{"data": input.Data})
	if err != nil {
		return err
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, input.CallbackURL, bytes.NewReader(body))
	if err != nil {
		return err
	}
	req.Header.Set("Content-Type", "application/json")
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode >= 400 {
		return fmt.Errorf("callback returned HTTP %d", resp.StatusCode)
	}
	return nil
}
