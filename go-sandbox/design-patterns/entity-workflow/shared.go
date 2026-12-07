// Package entityworkflow holds the examples for the Entity Workflow design
// pattern page on docs.temporal.io.
package entityworkflow

// ProfileData is the user profile an updateProfile Update sets.
type ProfileData struct {
	Name  string `json:"name"`
	Email string `json:"email"`
}
