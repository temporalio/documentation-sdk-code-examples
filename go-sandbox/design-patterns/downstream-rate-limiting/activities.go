package downstreamratelimiting

// @@@SNIPSTART go-pattern-downstream-rate-limiting-activity
import "context"

func CallApi(ctx context.Context, input string) (string, error) {
	return downstreamApi.Call(input)
}

// @@@SNIPEND
