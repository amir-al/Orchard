#!/usr/bin/env bash
# Retry transient Maven/Gradle HTTP 429 failures, never ordinary compiler errors.
set -euo pipefail
log=$(mktemp)
trap 'rm -f "$log"' EXIT
for attempt in 1 2 3; do
  if "$@" 2>&1 | tee "$log"; then
    exit 0
  else
    status=$?
  fi
  if (( attempt == 3 )) || ! grep -Eiq 'Received status code 429|HTTP (error )?429|429 Too Many Requests' "$log"; then
    exit "$status"
  fi
  delay=$((30 * attempt))
  echo "::warning::Dependency rate limit (HTTP 429); retrying in ${delay}s (attempt $((attempt + 1))/3)."
  sleep "$delay"
done
