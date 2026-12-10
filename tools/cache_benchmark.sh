#!/usr/bin/env bash
# Measures `bazel test //...` with a remote cache, and prints a Markdown table.
#
# Every run starts from an empty Bazel output base, like a new machine or a CI
# runner. Only the remote cache carries over between runs. Downloaded
# dependencies are reused from Bazel's repository cache, so this measures build
# work, not the network.
#
# Works on a temporary copy of the last commit (HEAD), with its own bazel-remote
# server, so it doesn't touch the working tree or your own cache.
#
#   tools/cache_benchmark.sh [extra bazel flags]
set -euo pipefail
cd "$(dirname "$0")/.."

export BAZEL_REMOTE_NAME=bazel-remote-benchmark
export BAZEL_REMOTE_GRPC_PORT=9093 BAZEL_REMOTE_HTTP_PORT=8086
SERVER="$PWD/tools/bazel_remote.sh"
WORK="$(mktemp -d)"
SRC="$WORK/src"
BASE="$WORK/output_base"

wipe_output_base() {
  (cd "$SRC" && bazel --output_base="$BASE" clean --expunge >/dev/null 2>&1) || true
  chmod -R u+w "$BASE" 2>/dev/null || true
  rm -rf "$BASE"
}
cleanup() {
  wipe_output_base
  rm -rf "$WORK"
  "$SERVER" wipe || true
}
trap cleanup EXIT

mkdir -p "$SRC"
git archive HEAD | tar -x -C "$SRC"
"$SERVER" wipe
"$SERVER" start >&2

# measure <label> [bazel flags]
measure() {
  local label="$1" log="$WORK/log"
  shift
  wipe_output_base
  echo "--- $label" >&2
  if ! (cd "$SRC" && bazel --output_base="$BASE" test //... --color=no --curses=no \
      --disk_cache= "$@") >"$log" 2>&1; then
    tail -50 "$log" >&2
    exit 1
  fi
  local elapsed processes tests hits executed
  elapsed="$(sed -n 's/.*Elapsed time: \([0-9.]*\)s.*/\1/p' "$log" | tail -1)"
  processes="$(sed -n 's/^.*INFO: \([0-9]* process.*\)/\1/p' "$log" | tail -1)"
  hits="$(sed -n 's/.*[^0-9]\([0-9][0-9]*\) remote cache hit.*/\1/p' <<<" $processes")"
  tests="$(sed -n 's/^Executed \([0-9]*\) out of \([0-9]*\) test.*/\1 of \2/p' "$log")"
  # Everything that isn't a cache hit or Bazel's own bookkeeping really ran.
  executed="$(tr ',' '\n' <<<"${processes#*:}" | sed 's/\.$//' |
    grep -vE 'cache hit|internal' | awk '{n += $1} END {print n + 0}')"
  echo "    $processes" >&2
  echo "| $label | $elapsed s | $executed | ${hits:-0} | $tests |" >>"$WORK/table"
}

CACHE="--remote_cache=grpc://127.0.0.1:$BAZEL_REMOTE_GRPC_PORT"
cat >"$WORK/table" <<'TABLE'
| Scenario | Wall time | Actions run | Remote cache hits | Tests run |
|---|---|---|---|---|
TABLE

measure "Cold: no cache" "$@"
measure "Cold: empty remote cache, filling it" "$CACHE" "$@"
measure "Cached: nothing changed" "$CACHE" "$@"
echo "# benchmark edit" >>"$SRC/python/analyzer/analyzer.py"
measure "Incremental: Python edit" "$CACHE" "$@"
git show HEAD:python/analyzer/analyzer.py >"$SRC/python/analyzer/analyzer.py"
echo "namespace telemetry { int BenchmarkEdit() { return 1; } }" >>"$SRC/cpp/telemetry/telemetry.cc"
measure "Incremental: C++ edit" "$CACHE" "$@"

cat "$WORK/table"
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then cat "$WORK/table" >>"$GITHUB_STEP_SUMMARY"; fi
