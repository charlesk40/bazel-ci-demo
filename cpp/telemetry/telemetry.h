#ifndef CPP_TELEMETRY_TELEMETRY_H_
#define CPP_TELEMETRY_TELEMETRY_H_

#include <cstddef>
#include <map>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

namespace telemetry {

// One reading from a sensor, e.g. "1700000000000,temp_c,21.5".
struct Sample {
  long long timestamp_ms = 0;
  std::string sensor;
  double value = 0.0;
};

// Aggregate statistics for one sensor.
struct Stats {
  std::size_t count = 0;
  double min = 0.0;
  double max = 0.0;
  double mean = 0.0;
};

// Parses a "timestamp_ms,sensor,value" line.
// Returns std::nullopt for headers, blank lines and malformed input.
std::optional<Sample> ParseLine(std::string_view line);

// Computes per-sensor statistics, keyed and ordered by sensor name.
std::map<std::string, Stats> Summarize(const std::vector<Sample>& samples);

}  // namespace telemetry

#endif  // CPP_TELEMETRY_TELEMETRY_H_
