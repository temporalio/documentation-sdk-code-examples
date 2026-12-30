#!/usr/bin/env bash
# Runs the Payload encryption samples against a dev server with the CustomerId
# Search Attribute registered. Starts a Worker with EncryptingDataConverter,
# runs its Workflow with the Temporal CLI, and checks that the result is stored
# encrypted and the Search Attribute set from Workflow code is not. Then checks
# that RoadRunner can't start a Worker whose converter also encrypts RawValue
# Payloads, and runs test-client.php. Needs the Temporal CLI, jq, openssl, and
# the RoadRunner binary at php-sandbox/rr (./vendor/bin/rr get). Run from
# anywhere:
#   best-practices/data-handling/data-encryption/test.sh
set -euo pipefail

cd "$(dirname "$0")"
RR=../../../rr
PORT=${TEMPORAL_TEST_PORT:-7299}
export TEMPORAL_ADDRESS="127.0.0.1:$PORT"
export RR_RPC_PORT=${RR_RPC_PORT:-6099}
export RR_RPC_PORT_2=$((RR_RPC_PORT + 1))
export ENCRYPTION_KEYS="k1=$(openssl rand -base64 32)"
export ENCRYPTION_ACTIVE_KEY_ID=k1
LOG=$(mktemp -d)
TQ=data-encryption

temporal server start-dev --headless --port "$PORT" --ui-port $((PORT + 1000)) \
  --search-attribute CustomerId=Keyword >"$LOG/server.log" 2>&1 &
SERVER=$!
PIDS=()
cleanup() {
  for p in ${PIDS[@]+"${PIDS[@]}"}; do kill "$p" 2>/dev/null || true; done
  kill "$SERVER" 2>/dev/null || true
  wait 2>/dev/null || true
}
trap cleanup EXIT

until temporal operator cluster health --address "$TEMPORAL_ADDRESS" >/dev/null 2>&1; do sleep 1; done

"$RR" serve -c .rr.yaml >"$LOG/rr.log" 2>&1 &
PIDS+=($!)

failures=0
check() { # name expected actual
  if [ "$2" == "$3" ]; then echo "ok   $1"; else echo "FAIL $1: expected '$2', got '$3'"; failures=$((failures + 1)); fi
}
t() { temporal "$@" --address "$TEMPORAL_ADDRESS"; }
b64() { printf '%s' "$1" | base64; }

id=EncryptedGreetingWorkflow-$RANDOM
t workflow execute --execution-timeout 30s --task-queue "$TQ" --type EncryptedGreetingWorkflow \
  --workflow-id "$id" --input '"Ana"' --input '"c-1"' >/dev/null
t workflow show -w "$id" --output json >"$LOG/history.json"
check result-encrypted "$(b64 binary/encrypted)" \
  "$(jq -r '.events[] | select(.eventType == "EVENT_TYPE_WORKFLOW_EXECUTION_COMPLETED") | .workflowExecutionCompletedEventAttributes.result.payloads[0].metadata.encoding' "$LOG/history.json")"
sa=$(t workflow describe -w "$id" --output json | jq -r '.workflowExecutionInfo.searchAttributes.indexedFields.CustomerId')
check search-attribute-plain "$(b64 json/plain)" "$(jq -r '.metadata.encoding' <<<"$sa")"
check search-attribute-value '"c-1"' "$(jq -r '.data' <<<"$sa" | base64 --decode)"

# RoadRunner stops when it can't decode the Worker's startup handshake.
status=0
"$RR" serve -c raw-values.rr.yaml >"$LOG/rr-raw-values.log" 2>&1 || status=$?
check raw-values-worker-fails 1 "$status"
check raw-values-error 1 "$(grep -c 'encoding binary/encrypted: payload encoding is not supported' "$LOG/rr-raw-values.log")"

php test-client.php "$LOG/history.json" || failures=$((failures + 1))

if [ "$failures" -gt 0 ]; then echo "logs: $LOG"; exit 1; fi
