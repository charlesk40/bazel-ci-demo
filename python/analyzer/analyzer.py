"""Flags sensors whose telemetry falls outside safe operating limits.

Input is the tab-separated summary printed by //cpp/telemetry:telemetry_cli
(sensor, count, min, max, mean). The analyzer can read a saved summary or run
the C++ tool itself on a raw CSV file.
"""

import argparse
import subprocess
import sys
from dataclasses import dataclass

# Safe operating range per sensor: (low, high), inclusive.
DEFAULT_LIMITS = {
    "temp_c": (-40.0, 85.0),
    "voltage_v": (24.0, 32.0),
    "pressure_kpa": (90.0, 110.0),
}


@dataclass(frozen=True)
class SensorSummary:
    sensor: str
    count: int
    min: float
    max: float
    mean: float


@dataclass(frozen=True)
class Anomaly:
    sensor: str
    reason: str


def parse_summary(text):
    """Parses telemetry_cli output into {sensor: SensorSummary}."""
    result = {}
    for line_no, line in enumerate(text.splitlines(), start=1):
        if not line.strip():
            continue
        fields = line.split("\t")
        if len(fields) != 5:
            raise ValueError(f"line {line_no}: expected 5 tab-separated fields, got {len(fields)}")
        sensor, count, lo, hi, mean = fields
        result[sensor] = SensorSummary(sensor, int(count), float(lo), float(hi), float(mean))
    return result


def find_anomalies(summary, limits=None):
    """Returns anomalies, sorted by sensor, for readings outside the limits.

    Sensors with no configured limit are reported so they don't go unnoticed.
    """
    limits = DEFAULT_LIMITS if limits is None else limits
    anomalies = []
    for sensor in sorted(summary):
        s = summary[sensor]
        if sensor not in limits:
            anomalies.append(Anomaly(sensor, "no limits configured"))
            continue
        low, high = limits[sensor]
        if s.min < low:
            anomalies.append(Anomaly(sensor, f"min {s.min:g} below limit {low:g}"))
        if s.max > high:
            anomalies.append(Anomaly(sensor, f"max {s.max:g} above limit {high:g}"))
    return anomalies


def run_cli(cli_path, csv_path):
    """Runs the C++ telemetry_cli on a CSV file and returns its summary text."""
    with open(csv_path, "rb") as f:
        proc = subprocess.run([cli_path], stdin=f, capture_output=True, text=True, check=True)
    return proc.stdout


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cli", help="path to telemetry_cli; with --csv, summarize raw data")
    parser.add_argument("--csv", help="raw telemetry CSV (requires --cli)")
    parser.add_argument("--summary", help="saved telemetry_cli output (default: stdin)")
    args = parser.parse_args(argv)

    if args.csv:
        if not args.cli:
            parser.error("--csv requires --cli")
        text = run_cli(args.cli, args.csv)
    elif args.summary:
        with open(args.summary) as f:
            text = f.read()
    else:
        text = sys.stdin.read()

    summary = parse_summary(text)
    anomalies = find_anomalies(summary)
    for s in summary.values():
        print(f"{s.sensor:<14} n={s.count:<5} min={s.min:<9g} max={s.max:<9g} mean={s.mean:g}")
    if anomalies:
        print(f"\n{len(anomalies)} anomaly(ies):")
        for a in anomalies:
            print(f"  - {a.sensor}: {a.reason}")
        return 2
    print("\nAll sensors within limits.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
