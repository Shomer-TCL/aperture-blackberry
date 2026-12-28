#!/usr/bin/env bash
# Retry only identifiable dependency download rate limits/service unavailability.
set -uo pipefail
log="$(mktemp)"
trap 'rm -f "$log"' EXIT
for attempt in 1 2 3; do
  "$@" 2>&1 | tee "$log"
  code=${PIPESTATUS[0]}
  if (( code == 0 )); then exit 0; fi
  if (( attempt == 3 )) ||
     ! grep -Eiq 'received status code (429|502|503|504) from server|HTTP (429|502|503|504)' "$log" ||
     ! grep -Eiq 'Could not (GET|HEAD|download|resolve|get resource)|Could not resolve all files for configuration' "$log" ||
     grep -Eiq '^e: |tests completed, [1-9][0-9]* failed|Compilation error|Compilation failed' "$log"; then
    exit "$code"
  fi
  sleep $((attempt * 10))
done
