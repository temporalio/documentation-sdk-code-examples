#!/usr/bin/env bash
# Runs a Worker with the plugins from the Plugins guide against a dev server,
# and checks that:
#  - WorkflowPlugin registered HelloWorkflow
#  - ActivityPlugin registered SomeActivity
#  - InterceptorPlugin's Worker interceptor ran before the Activity
#  - ConverterPlugin's Data Converter wrote the Workflow result
# Then runs test-client.php for the Client code. Needs the Temporal CLI, jq,
# and the RoadRunner binary at php-sandbox/rr (./vendor/bin/rr get). Run from
# anywhere:
#   develop/plugins-guide/test.sh
set -euo pipefail

cd "$(dirname "$0")"
RR=../../rr
PORT=${TEMPORAL_TEST_PORT:-7299}
export TEMPORAL_ADDRESS="127.0.0.1:$PORT"
export RR_RPC_PORT=${RR_RPC_PORT:-6099}
LOG=$(mktemp -d)

temporal server start-dev --headless --port "$PORT" --ui-port $((PORT + 1000)) >"$LOG/server.log" 2>&1 &
SERVER=$!
RR_PID=
cleanup() {
  [ -n "$RR_PID" ] && kill "$RR_PID" 2>/dev/null || true
  kill "$SERVER" 2>/dev/null || true
  wait 2>/dev/null || true
}
trap cleanup EXIT

until temporal operator cluster health --address "$TEMPORAL_ADDRESS" >/dev/null 2>&1; do sleep 1; done

"$RR" serve -c .rr.yaml >"$LOG/rr.log" 2>&1 &
RR_PID=$!

failures=0
check() { # name expected actual
  if [ "$2" == "$3" ]; then echo "ok   $1"; else echo "FAIL $1: expected '$2', got '$3'"; failures=$((failures + 1)); fi
}
t() { temporal "$@" --address "$TEMPORAL_ADDRESS"; }
run() { # type id [input]
  t workflow execute --execution-timeout 1m --task-queue my-task-queue --type "$1" -w "$2" ${3:+--input "$3"} --output json 2>&1 \
    | jq -c '.result' 2>/dev/null || true
}

check workflow-plugin '"Hello, World!"' "$(run HelloWorkflow hello-1 '"World"')"

# The Workflow returns Money, which only MoneyPayloadConverter writes as a string.
check converter-plugin '"12.34 USD"' "$(run CheckPluginsWorkflow check-1)"
check activity-plugin 'someActivity' "$(t workflow show -w check-1 --output json \
  | jq -r '[.events[] | .activityTaskScheduledEventAttributes.activityType.name // empty][0]')"
sleep 1
if grep -q 'SomeWorkerInterceptor: Activity started' "$LOG/rr.log"; then check interceptor-plugin ok ok; else check interceptor-plugin 'log line' missing; fi

# Client code
if php test-client.php >"$LOG/test-client.log" 2>&1; then
  check test-client ok ok
else
  check test-client passes "see $LOG/test-client.log"
fi

if [ "$failures" -gt 0 ]; then echo "logs: $LOG"; exit 1; fi
