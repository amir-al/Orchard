#!/usr/bin/env bash
# Retry rate limits and transient HTTP service errors, not ordinary compiler failures.
set -euo pipefail
if (( $# == 0 )); then echo "Usage: run-gradle.sh command [args...]" >&2; exit 64; fi
log=$(mktemp)
trap 'rm -f "$log"' EXIT
max_attempts=5
for ((attempt=1; attempt<=max_attempts; attempt++)); do
  # Capture the actual command exit status, not tee's status.
  set +e
  "$@" 2>&1 | tee "$log"
  statuses=("${PIPESTATUS[@]}")
  set -e
  status="${statuses[0]}"
  if (( statuses[1] != 0 )); then
    echo "::error::Unable to record Gradle output."
    exit "${statuses[1]}"
  fi
  if (( status == 0 )); then exit 0; fi
  if ! grep -Eiq 'Received status code (429|502|503|504)([^0-9]|$)|HTTP (error )?(429|502|503|504)([^0-9]|$)|429 Too Many Requests' "$log"; then
    exit "$status"
  fi
  if (( attempt == max_attempts )); then
    echo "::error::Dependency service retries exhausted ($max_attempts attempts). See HTTP errors above."
    if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
      echo "Dependency service temporarily unavailable: retry limit exhausted." >> "$GITHUB_STEP_SUMMARY"
    fi
    exit "$status"
  fi
  # 60, 120, 240, 480 seconds plus up to 30 seconds jitter; bounded at 510s per delay.
  delay=$((60 * (1 << (attempt - 1)) + RANDOM % 31))
  echo "::warning::Transient dependency HTTP error; retrying in ${delay}s (attempt $((attempt + 1))/$max_attempts)."
  sleep "$delay"
done
