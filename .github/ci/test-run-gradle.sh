#!/usr/bin/env bash
# No network, Gradle distribution or real sleep required.
set -euo pipefail
dir=$(cd "$(dirname "$0")" && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
export TEST_COUNT="$tmp/count" TEST_DELAYS="$tmp/delays"
cat > "$tmp/sleep" <<'SH'
#!/usr/bin/env bash
printf '%s\n' "$1" >> "$TEST_DELAYS"
SH
cat > "$tmp/fake-gradle" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
n=0
[[ ! -f "$TEST_COUNT" ]] || n=$(cat "$TEST_COUNT")
n=$((n+1))
echo "$n" > "$TEST_COUNT"
case "$1" in
  ok) exit 0 ;;
  retry) if (( n < 3 )); then echo 'Received status code 429 from server: Too Many Requests'; exit 7; fi ;;
  unavailable) echo 'Received status code 503 from server'; exit 9 ;;
  compiler) echo 'error: cannot find symbol'; exit 42 ;;
  not-http) echo 'Received status code 4290'; exit 43 ;;
esac
SH
chmod +x "$tmp/sleep" "$tmp/fake-gradle"
export PATH="$tmp:$PATH"
unset GITHUB_STEP_SUMMARY
check() {
  local scenario="$1" expected="$2" attempts="$3" rc=0
  rm -f "$TEST_COUNT" "$TEST_DELAYS"
  bash "$dir/run-gradle.sh" "$tmp/fake-gradle" "$scenario" > "$tmp/output" 2>&1 || rc=$?
  [[ "$rc" == "$expected" && "$(cat "$TEST_COUNT")" == "$attempts" ]] || { cat "$tmp/output"; exit 1; }
  local n=0 delay base
  if [[ -f "$TEST_DELAYS" ]]; then
    while read -r delay; do
      base=$((60 * (1 << n)))
      (( delay >= base && delay <= base+30 )) || exit 1
      n=$((n+1))
    done < "$TEST_DELAYS"
  fi
  (( n == attempts-1 ))
}
check ok 0 1
check retry 0 3
check unavailable 9 5
check compiler 42 1
check not-http 43 1
echo "Gradle retry tests passed (5 scenarios)."
