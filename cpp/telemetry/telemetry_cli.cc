// Reads "timestamp_ms,sensor,value" lines on stdin and prints one
// tab-separated summary row per sensor: sensor, count, min, max, mean.
#include <cstdio>
#include <iostream>
#include <string>
#include <vector>

#include "cpp/telemetry/telemetry.h"

int main() {
  std::vector<telemetry::Sample> samples;
  std::string line;
  int skipped = 0;
  while (std::getline(std::cin, line)) {
    if (auto sample = telemetry::ParseLine(line)) {
      samples.push_back(*std::move(sample));
    } else {
      ++skipped;
    }
  }

  for (const auto& [sensor, st] : telemetry::Summarize(samples)) {
    std::printf("%s\t%zu\t%.3f\t%.3f\t%.3f\n", sensor.c_str(), st.count, st.min, st.max, st.mean);
  }
  if (skipped > 0) std::fprintf(stderr, "skipped %d unparsable line(s)\n", skipped);
  return samples.empty() ? 1 : 0;
}
