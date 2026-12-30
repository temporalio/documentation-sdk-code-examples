#!/usr/bin/env bash
# Runs the Workflows from the Task Queue Priority and Fairness page against a
# dev server, and checks the priority key, fairness key, and fairness weight on
# the Activity and Child Workflow events in each Event History. Then runs
# test-client.php for the Client code. Needs the Temporal CLI, jq, and the
# RoadRunner binary at php-sandbox/rr (./vendor/bin/rr get). Run from anywhere:
#   develop/task-queue-priority-fairness/test.sh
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
run() { # type id
  t workflow execute --execution-timeout 1m --task-queue my-task-queue --type "$1" -w "$2" --input '"12345"' --output json 2>&1 \
    | jq -c '.result' 2>/dev/null || true
}
priority() { # id event-attributes -> priority of the first matching event, as compact JSON
  t workflow show -w "$1" --output json | jq -c "[.events[] | .$2 // empty][0].priority"
}

check priority-result '"charged 12345"' "$(run ChargeCustomer priority-1)"
check priority-activity '{"priorityKey":3}' "$(priority priority-1 activityTaskScheduledEventAttributes)"
check priority-child '{"priorityKey":1}' "$(priority priority-1 startChildWorkflowExecutionInitiatedEventAttributes)"
child=$(t workflow show -w priority-1 --output json \
  | jq -r '[.events[] | .childWorkflowExecutionStartedEventAttributes // empty][0].workflowExecution.workflowId')
check priority-child-started '{"priorityKey":1}' "$(priority "$child" workflowExecutionStartedEventAttributes)"

check fairness-result '"charged 12345"' "$(run FairChargeCustomer fairness-1)"
fair='{"priorityKey":1,"fairnessKey":"a-key","fairnessWeight":3.14}'
check fairness-activity "$fair" "$(priority fairness-1 activityTaskScheduledEventAttributes)"
check fairness-child "$fair" "$(priority fairness-1 startChildWorkflowExecutionInitiatedEventAttributes)"

# Client code
if php test-client.php >"$LOG/test-client.log" 2>&1; then
  check test-client ok ok
else
  check test-client passes "see $LOG/test-client.log"
fi

if [ "$failures" -gt 0 ]; then echo "logs: $LOG"; exit 1; fi
