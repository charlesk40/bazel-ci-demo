#!/usr/bin/env bash
# Runs a bazel-remote cache server in Docker, reachable only from this machine
# (it has no password).
#
#   tools/bazel_remote.sh start    start it
#   tools/bazel_remote.sh status   show what it's storing
#   tools/bazel_remote.sh stop     stop it, keeping the cached data
#   tools/bazel_remote.sh wipe     stop it and delete the cached data
#
# Then build with: bazel test //... --config=remote-cache
set -euo pipefail

# v2.6.4, pinned by digest.
IMAGE="buchgr/bazel-remote-cache@sha256:10285c1183e606679eb450b725c2495c055a45eb532a6c80f6b6f9771f6d2f67"
NAME="${BAZEL_REMOTE_NAME:-bazel-remote}" # also the name of the data volume
GRPC_PORT="${BAZEL_REMOTE_GRPC_PORT:-9092}" # Bazel talks to this
HTTP_PORT="${BAZEL_REMOTE_HTTP_PORT:-8085}" # /status
MAX_SIZE_GB=5                               # oldest entries are evicted past this

stop() { docker rm -f "$NAME" >/dev/null 2>&1 || true; }

case "${1:-}" in
  start)
    stop
    docker run -d --name "$NAME" \
      -p "127.0.0.1:$GRPC_PORT:9092" -p "127.0.0.1:$HTTP_PORT:8080" \
      -v "$NAME:/data" "$IMAGE" --dir /data --max_size "$MAX_SIZE_GB" >/dev/null
    if ! curl -sf --retry 30 --retry-delay 1 --retry-all-errors \
        "http://127.0.0.1:$HTTP_PORT/status" >/dev/null; then
      docker logs "$NAME" >&2
      exit 1
    fi
    echo "bazel-remote is running: grpc://127.0.0.1:$GRPC_PORT"
    ;;
  status) curl -sf "http://127.0.0.1:$HTTP_PORT/status" ;;
  stop) stop ;;
  wipe)
    stop
    docker volume rm -f "$NAME" >/dev/null
    ;;
  *)
    echo "usage: $0 start|status|stop|wipe" >&2
    exit 2
    ;;
esac
