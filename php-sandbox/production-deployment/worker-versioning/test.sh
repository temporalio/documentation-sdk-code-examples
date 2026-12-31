#!/usr/bin/env bash
# Runs the versioned Worker from the Worker Versioning pages against a dev
# server with Build ID 1.0, makes that version current, and checks the
# Versioning Behavior of each Workflow: HelloWorld is Pinned by its attribute,
# and GreetingWorkflow gets the Worker's AutoUpgrade default. Needs the
# Temporal CLI, jq, and the RoadRunner binary at php-sandbox/rr
# (./vendor/bin/rr get). Run from anywhere:
#   production-deployment/worker-versioning/test.sh
set -euo pipefail

cd "$(dirname "$0")"
RR=../../rr
PORT=${TEMPORAL_TEST_PORT:-7299}
export TEMPORAL_ADDRESS="127.0.0.1:$PORT"
export RR_RPC_PORT=${RR_RPC_PORT:-6099}
export MY_BUILD_ID=1.0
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
  t workflow execute --execution-timeout 1m --task-queue my-task-queue --type "$1" -w "$2" --output json 2>&1 \
    | jq -c '.result' 2>/dev/null || true
}
behavior() { # id
  t workflow describe -w "$1" --output json | jq -r '.workflowExecutionInfo.versioningInfo.behavior'
}

# The version exists once the Worker polls with it.
for _ in $(seq 1 30); do
  t worker deployment describe-version --deployment-name llm_srv --build-id "$MY_BUILD_ID" >/dev/null 2>&1 && break
  sleep 1
done
check worker-polls-task-queue my-task-queue "$(t worker deployment describe-version --deployment-name llm_srv \
  --build-id "$MY_BUILD_ID" --output json | jq -r '[.taskQueuesInfos[].name] | unique | .[0]')"
t worker deployment set-current-version --deployment-name llm_srv --build-id "$MY_BUILD_ID" --yes >/dev/null

check pinned-result '"Hello, World!"' "$(run HelloWorld hello-1)"
check pinned-behavior VERSIONING_BEHAVIOR_PINNED "$(behavior hello-1)"
check default-result '"Hello!"' "$(run GreetingWorkflow greeting-1)"
check default-behavior VERSIONING_BEHAVIOR_AUTO_UPGRADE "$(behavior greeting-1)"
check version llm_srv.1.0 "$(t workflow describe -w hello-1 --output json | jq -r '.workflowExecutionInfo.versioningInfo.version')"

if [ "$failures" -gt 0 ]; then echo "logs: $LOG"; exit 1; fi
