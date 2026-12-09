# bazel-ci-demo

A small multi-language Bazel monorepo for practicing build and CI infrastructure:
hermetic toolchains, cross-language dependencies, caching, and (next) CI with a
remote cache and distroless container images.

## What's here

| Path | Language | What it does |
|---|---|---|
| `cpp/telemetry` | C++ | Parses `timestamp_ms,sensor,value` telemetry and computes per-sensor stats; GoogleTest unit tests; `telemetry_cli` binary |
| `python/analyzer` | Python | Flags sensors outside safe operating limits; unit tests |
| `python/analyzer:integration_test` | C++ + Python | Python test that runs the C++ binary, wired together through Bazel runfiles |
| `data` | — | Sample telemetry, including an out-of-range reading and a corrupted line |

```
data/sample_telemetry.csv ──► //cpp/telemetry:telemetry_cli ──► //python/analyzer
                                       ▲                                ▲
                          //cpp/telemetry:telemetry_test   //python/analyzer:integration_test
```

## Quick start

Requires [Bazelisk](https://github.com/bazelbuild/bazelisk) (installed as `bazel`); it
downloads the Bazel version pinned in `.bazelversion`. Python comes from a hermetic
toolchain, so the machine's `python3` isn't used.

```bash
bazel test //...                      # build everything and run all tests
bazel build //cpp/telemetry:telemetry_cli
./bazel-bin/cpp/telemetry/telemetry_cli < data/sample_telemetry.csv

# Full pipeline: C++ summarizes, Python flags anomalies (exit code 2 if any)
bazel run //python/analyzer -- \
  --cli "$PWD/bazel-bin/cpp/telemetry/telemetry_cli" \
  --csv "$PWD/data/sample_telemetry.csv"
```

## Build times (MacBook, Apple silicon)

| Scenario | Wall time | Notes |
|---|---|---|
| Cold build + test (empty cache, toolchains downloaded) | 30.6 s | 80 actions, including GoogleTest |
| Fully cached rerun | 0.13 s | 0 of 3 tests executed |
| Python-only change | 1.1 s | C++ test result reused from cache |

## Versions

Bazel 9.3.3 (Bzlmod only) · rules_cc 0.2.28 · rules_python 2.5.0 (Python 3.12) · googletest 1.18.0.bcr.1

## Roadmap

- [x] Bzlmod setup, C++ library + GoogleTest, Python analyzer + tests, cross-language integration test
- [ ] Go ingest service (rules_go / Gazelle)
- [ ] GitHub Actions CI with Bazel disk/repository caching
- [ ] Self-hosted `bazel-remote` cache; measure cold vs. cached vs. incremental CI builds
- [ ] Java service (embedded Jetty) and distroless images: `rules_oci` vs. Chainguard `apko`
