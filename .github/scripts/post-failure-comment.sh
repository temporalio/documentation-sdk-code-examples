#!/usr/bin/env bash
# Posts one PR comment per workflow that says which jobs failed and why, using
# the sections report-failure.sh saved for each failed job. Later runs update
# the same comment; once every job passes it says so instead.
#
# Usage: post-failure-comment.sh <failures-dir>
# <failures-dir> holds one folder per downloaded ci-failures-<job> artifact.
# Environment: GH_TOKEN, GH_REPO, PR_NUMBER, WORKFLOW_NAME, RUN_URL, HEAD_SHA,
# and NEEDS_JSON (the workflow's `needs` context as JSON).

set -euo pipefail

dir="$1"
marker="<!-- ci-failure-report: ${WORKFLOW_NAME} -->"
# GitHub rejects comments over 65,536 characters.
max_chars=60000

existing="$(gh api --paginate "repos/$GH_REPO/issues/$PR_NUMBER/comments" \
  --jq ".[] | select(.body | contains(\"$marker\")) | .id" | head -n 1)"

failed_jobs="$(jq -r 'to_entries[] | select(.value.result == "failure") | .key' <<<"$NEEDS_JSON")"

body="$(mktemp)"
trap 'rm -f "$body"' EXIT

if [ -z "$failed_jobs" ]; then
  # Nothing failed. Only touch the comment if an earlier run left one.
  [ -n "$existing" ] || exit 0
  {
    echo "$marker"
    echo "### :white_check_mark: ${WORKFLOW_NAME} passes"
    echo
    echo "Every job passes as of ${HEAD_SHA}. [Run](${RUN_URL})"
  } >"$body"
else
  {
    echo "$marker"
    echo "### :x: ${WORKFLOW_NAME} failed"
    echo
    echo "Failed as of ${HEAD_SHA}. [Full run log](${RUN_URL})"
    for job in $failed_jobs; do
      echo
      echo "### ${job}"
      echo
      report="$dir/ci-failures-${job}/${job}.md"
      if [ -s "$report" ]; then
        cat "$report"
      else
        echo "This job failed outside the reported checks (for example, during setup or by timing out). See the run log."
      fi
    done
  } >"$body"
  if [ "$(wc -c <"$body")" -gt "$max_chars" ]; then
    head -c "$max_chars" "$body" >"$body.cut"
    printf '\n```\n\n_Cut short: see the run log for the rest._\n' >>"$body.cut"
    mv "$body.cut" "$body"
  fi
fi

if [ -n "$existing" ]; then
  gh api --method PATCH "repos/$GH_REPO/issues/comments/$existing" -F body=@"$body" >/dev/null
  echo "Updated comment $existing"
else
  gh api --method POST "repos/$GH_REPO/issues/$PR_NUMBER/comments" -F body=@"$body" >/dev/null
  echo "Posted a comment"
fi
