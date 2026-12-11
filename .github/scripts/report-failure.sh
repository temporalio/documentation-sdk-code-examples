#!/usr/bin/env bash
# Runs a command and, when it fails, reports why: an error annotation on the
# workflow run (shown on the PR's Checks tab) and a section in the job summary
# with the error lines from the command's output.
#
# Usage: report-failure.sh <label> <command> [args...]
# <label> names what failed, such as a module or file path. Exits with the
# command's exit code, so callers can write `report-failure.sh ... || status=1`.

set -uo pipefail

label="$1"
shift

log="$(mktemp)"
trap 'rm -f "$log"' EXIT

"$@" 2>&1 | tee "$log"
code=${PIPESTATUS[0]}
[ "$code" -eq 0 ] && exit 0

# Keep the lines that say what went wrong; Maven's trailing help text and
# Cargo's "could not compile" line add nothing. Maven prints each compile error
# twice (a short list, then with details), so keep only the last copy of a
# repeated line. Fall back to the end of the output when no line matches.
reverse() { awk '{ line[NR] = $0 } END { for (i = NR; i > 0; i--) print line[i] }'; }
errors="$(tr -d '\r' <"$log" \
  | grep -E '(\[ERROR\]|\berror\b|\bError\b|ERROR:|FAILED|Parse error|SyntaxError|cannot find|undefined:)' \
  | grep -vE '\[ERROR\] *(->|$|Re-run Maven|For more information|To see the full stack|\[Help)|^error: could not compile|^error: aborting due to' \
  | reverse | awk '/^\[ERROR\]   / || !seen[$0]++' | reverse \
  | head -n 40)"
[ -n "$errors" ] || errors="$(tr -d '\r' <"$log" | tail -n 40)"

# Show paths relative to the repo root.
root="${GITHUB_WORKSPACE:-$(git rev-parse --show-toplevel 2>/dev/null || pwd)}/"
errors="${errors//"$root"/}"

# Workflow commands need % and newlines escaped to keep a multi-line message.
escaped="$(printf '%s' "$errors" | sed 's/%/%25/g' | awk 'NR > 1 { printf "%%0A" } { printf "%s", $0 }')"
echo "::error title=Failed: ${label}::${escaped}"

if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  {
    echo "### :x: \`${label}\`"
    echo
    echo "Exit code ${code} from \`$*\`"
    echo
    echo '```'
    echo "$errors"
    echo '```'
    echo
  } >>"$GITHUB_STEP_SUMMARY"
fi

exit "$code"
