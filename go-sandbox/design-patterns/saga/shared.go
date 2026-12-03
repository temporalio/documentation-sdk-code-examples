package saga

import (
	"go.temporal.io/sdk/client"
	"go.temporal.io/sdk/contrib/envconfig"
)

// TaskQueue is the Task Queue the Saga Worker polls.
const TaskQueue = "design-patterns-saga"

// OpenAccountRequest carries everything each step and compensation needs.
type OpenAccountRequest struct {
	AccountID     string `json:"accountId"`
	Address       string `json:"address"`
	ClientEmail   string `json:"clientEmail"`
	BankAccountID string `json:"bankAccountId"`
}

// ClientOptions loads connection settings from the environment configuration
// (TEMPORAL_ADDRESS, TEMPORAL_PROFILE, or the TOML config file), and falls back
// to a local dev server when nothing is configured.
func ClientOptions() (client.Options, error) {
	opts, err := envconfig.LoadDefaultClientOptions()
	if err != nil {
		return opts, err
	}
	if opts.HostPort == "" {
		opts.HostPort = client.DefaultHostPort
	}
	if opts.Namespace == "" {
		opts.Namespace = client.DefaultNamespace
	}
	return opts, nil
}
