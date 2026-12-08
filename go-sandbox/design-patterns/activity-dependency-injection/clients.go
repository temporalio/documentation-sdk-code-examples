package activitydependencyinjection

import (
	"errors"
	"fmt"
	"sync"
)

// DBClient stores payments.
type DBClient interface {
	ProcessPayment(orderID string, amount int) (string, error)
}

// EmailClient sends email.
type EmailClient interface {
	Send(to string, subject string, body string) error
}

// PaymentAPI charges a customer through an outside payment service.
type PaymentAPI interface {
	Charge(orderID string, amount int) (string, error)
}

// Payment is a payment recorded by InMemoryDBClient.
type Payment struct {
	OrderID string
	Amount  int
}

// InMemoryDBClient is a DBClient that keeps payments in memory. It's safe for
// concurrent use, so one instance can serve every Activity execution on a Worker.
type InMemoryDBClient struct {
	mu       sync.Mutex
	payments []Payment
}

func NewInMemoryDBClient() *InMemoryDBClient {
	return &InMemoryDBClient{}
}

func (c *InMemoryDBClient) ProcessPayment(orderID string, amount int) (string, error) {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.payments = append(c.payments, Payment{OrderID: orderID, Amount: amount})
	return fmt.Sprintf("receipt-%s", orderID), nil
}

func (c *InMemoryDBClient) Payments() []Payment {
	c.mu.Lock()
	defer c.mu.Unlock()
	return append([]Payment(nil), c.payments...)
}

// Email is a message recorded by InMemoryEmailClient.
type Email struct {
	To      string
	Subject string
	Body    string
}

// InMemoryEmailClient is an EmailClient that records messages instead of
// sending them.
type InMemoryEmailClient struct {
	mu   sync.Mutex
	sent []Email
}

func NewInMemoryEmailClient() *InMemoryEmailClient {
	return &InMemoryEmailClient{}
}

func (c *InMemoryEmailClient) Send(to string, subject string, body string) error {
	c.mu.Lock()
	defer c.mu.Unlock()
	c.sent = append(c.sent, Email{To: to, Subject: subject, Body: body})
	return nil
}

func (c *InMemoryEmailClient) Sent() []Email {
	c.mu.Lock()
	defer c.mu.Unlock()
	return append([]Email(nil), c.sent...)
}

// ErrPaymentAPIUnavailable is returned by a FakePaymentAPI that is down.
var ErrPaymentAPIUnavailable = errors.New("payment API unavailable")

// FakePaymentAPI is a PaymentAPI that counts its calls and fails every call
// while Down is set.
type FakePaymentAPI struct {
	mu    sync.Mutex
	Down  bool
	calls int
}

func NewFakePaymentAPI() *FakePaymentAPI {
	return &FakePaymentAPI{}
}

func (a *FakePaymentAPI) Charge(orderID string, amount int) (string, error) {
	a.mu.Lock()
	defer a.mu.Unlock()
	a.calls++
	if a.Down {
		return "", ErrPaymentAPIUnavailable
	}
	return fmt.Sprintf("charge-%s", orderID), nil
}

func (a *FakePaymentAPI) Calls() int {
	a.mu.Lock()
	defer a.mu.Unlock()
	return a.calls
}
