#!/usr/bin/env bash
# Runs the Workflows from the Cancellation page against a dev server and checks
# that the Activity receives the cancellation, cleans up, and ends canceled, and
# that a canceled Workflow runs its cleanup Activity in a detached scope.
# Needs the Temporal CLI, jq, and the RoadRunner binary at php-sandbox/rr
# (./vendor/bin/rr get). Run from anywhere:
#   workflows/cancellation/test.sh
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

id=cancel-activity-$RANDOM
result=$(t workflow execute --execution-timeout 45s --task-queue cancellation --type CancelActivityWorkflow \
  --workflow-id "$id" --output json | jq -r '.result')
check result 'Activity canceled' "$result"

events=$(t workflow show -w "$id" --output json | jq -r '[.events[].eventType] | join(",")')
case "$events" in *ACTIVITY_TASK_CANCEL_REQUESTED*) check cancel-requested ok ok ;; *) check cancel-requested ACTIVITY_TASK_CANCEL_REQUESTED "$events" ;; esac
# WaitCancellationCompleted: the Activity acknowledged the cancellation before the Workflow completed.
case "$events" in *ACTIVITY_TASK_CANCELED*WORKFLOW_EXECUTION_COMPLETED*) check activity-canceled ok ok ;; *) check activity-canceled "ACTIVITY_TASK_CANCELED before completion" "$events" ;; esac

if grep -q "processItems canceled after" "$LOG/rr.log"; then check activity-cleanup ok ok; else check activity-cleanup "cleanup log line" missing; fi

# Cancel a Workflow while its Activity runs, then check the cleanup Activity.
cancel_after_start() { # type id -> close status
  t workflow start --task-queue cancellation --type "$1" -w "$2" --execution-timeout 45s >/dev/null
  # Wait for the Activity to start before canceling.
  for _ in $(seq 20); do
    t workflow show -w "$2" --output json | jq -e '.events[] | select(.eventType == "EVENT_TYPE_ACTIVITY_TASK_STARTED")' >/dev/null 2>&1 && break
    sleep 1
  done
  t workflow cancel -w "$2" >/dev/null
  t workflow result -w "$2" >/dev/null 2>&1 || true
  t workflow describe -w "$2" --output json | jq -r '.workflowExecutionInfo.status'
}
activity_types() { # id -> scheduled Activity types
  t workflow show -w "$1" --output json \
    | jq -r '[.events[] | select(.eventType == "EVENT_TYPE_ACTIVITY_TASK_SCHEDULED") | .activityTaskScheduledEventAttributes.activityType.name] | join(",")'
}

id=cleanup-$RANDOM
check cleanup-status WORKFLOW_EXECUTION_STATUS_CANCELED "$(cancel_after_start CleanupWorkflow "$id")"
check cleanup-scheduled processItems,releaseResources "$(activity_types "$id")"
check cleanup-ran 1 "$(grep -c 'releaseResources ran' "$LOG/rr.log" || true)"

# Without a detached scope, the cleanup Activity is never scheduled.
id=cleanup-no-detach-$RANDOM
check no-detach-status WORKFLOW_EXECUTION_STATUS_CANCELED "$(cancel_after_start CleanupWithoutDetachWorkflow "$id")"
check no-detach-not-scheduled processItems "$(activity_types "$id")"

if [ "$failures" -gt 0 ]; then echo "logs: $LOG"; exit 1; fi
