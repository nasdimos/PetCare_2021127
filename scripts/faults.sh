#!/usr/bin/env bash
# Switch the pet registry's fault mode for live demos.
# Usage: scripts/faults.sh <none|slow|slow-after|down|garbage> [count]
#   slow        delay 5 s BEFORE handling (request not processed yet when the client times out)
#   slow-after  handle, THEN delay 5 s (the write happened, but the client sees a timeout)
#   down        answer 503
#   garbage     answer 200 with a body that breaks the contract
# count: how many requests are affected (default: until reset with "none")
set -euo pipefail
URL="${REGISTRY_URL:-http://localhost:8081}"
: "${REGISTRY_API_TOKEN:?export REGISTRY_API_TOKEN first}"
COUNT="${2:--1}"
case "${1:-}" in
  none)       curl -s -X DELETE "$URL/admin/faults" -H "Authorization: Bearer $REGISTRY_API_TOKEN"; echo; exit ;;
  slow)       BODY="{\"mode\":\"DELAY_BEFORE\",\"delayMs\":5000,\"remaining\":$COUNT}" ;;
  slow-after) BODY="{\"mode\":\"DELAY_AFTER\",\"delayMs\":5000,\"remaining\":$COUNT}" ;;
  down)       BODY="{\"mode\":\"ERROR_503\",\"delayMs\":0,\"remaining\":$COUNT}" ;;
  garbage)    BODY="{\"mode\":\"GARBAGE\",\"delayMs\":0,\"remaining\":$COUNT}" ;;
  *) echo "usage: $0 <none|slow|slow-after|down|garbage> [count]"; exit 1 ;;
esac
curl -s -X PUT "$URL/admin/faults" -H "Authorization: Bearer $REGISTRY_API_TOKEN" -H 'Content-Type: application/json' -d "$BODY"; echo
