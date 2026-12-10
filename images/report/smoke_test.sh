#!/usr/bin/env bash
# Builds both report images, runs each in Docker and checks /summary, which only
# works if the JVM, the C++ binary and the data files all work inside.
#
#   images/report/smoke_test.sh [extra bazel flags, e.g. --config=ci]
set -euo pipefail
cd "$(dirname "$0")/../.."

name="report-smoke-$$"
cleanup() {
  status=$?
  if [ "$status" -ne 0 ]; then docker logs "$name" 2>&1 || true; fi
  docker rm -f "$name" >/dev/null 2>&1 || true
}
trap cleanup EXIT

for target in load load_apko; do
  bazel run "$@" "//images/report:$target"
done

for image in report report-apko; do
  echo "=== $image"
  # Publish on any free local port.
  docker run -d --name "$name" -p 127.0.0.1::8081 "bazel-ci-demo/$image:latest" >/dev/null
  address="$(docker port "$name" 8081/tcp)"
  curl -sf --retry 30 --retry-delay 1 --retry-all-errors "http://$address/healthz" >/dev/null
  summary="$(curl -sf "http://$address/summary")"
  echo "$summary"
  grep -q 'min 22.8 below limit 24' <<<"$summary"
  docker rm -f "$name" >/dev/null
done

docker image ls --filter 'reference=bazel-ci-demo/*'
