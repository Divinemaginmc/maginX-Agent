#!/usr/bin/env bash
# Keep full diagnostics in the job log, and put the actual failure on the check
# instead of just "Process completed with exit code 1".
set -euo pipefail
log=$(mktemp)
trap 'rm -f "$log"' EXIT
if ! ./gradlew "$@" --console=plain --stacktrace 2>&1 | tee "$log"; then
  reason=$(awk '
    /^FAILURE:/ { report=1 }
    /^\* Try:/ { report=0 }
    report || /^e: |: error: |^ERROR: |^Exception in thread | > .* FAILED/ { print }
  ' "$log")
  reason=${reason:-$(tail -n 20 "$log")}
  reason=${reason:0:6000}
  # Escape workflow-command data, including newlines from the compiler.
  reason=${reason//'%'/'%25'}
  reason=${reason//$'\r'/'%0D'}
  echo "::error title=Gradle $1::${reason//$'\n'/'%0A'}"
  exit 1
fi
