#include "cpp/telemetry/telemetry.h"

#include <algorithm>
#include <cerrno>
#include <cmath>
#include <cstdlib>

namespace telemetry {
namespace {

std::string_view Trim(std::string_view s) {
  const auto not_space = [](char c) { return c != ' ' && c != '\t' && c != '\r' && c != '\n'; };
  const auto begin = std::find_if(s.begin(), s.end(), not_space);
  const auto end = std::find_if(s.rbegin(), s.rend(), not_space).base();
  return begin < end ? std::string_view(&*begin, end - begin) : std::string_view();
}

// Splits on ',' into exactly three fields; returns false otherwise.
bool SplitThree(std::string_view line, std::string_view out[3]) {
  for (int i = 0; i < 2; ++i) {
    const auto comma = line.find(',');
    if (comma == std::string_view::npos) return false;
    out[i] = Trim(line.substr(0, comma));
    line.remove_prefix(comma + 1);
  }
  if (line.find(',') != std::string_view::npos) return false;
  out[2] = Trim(line);
  return true;
}

}  // namespace

std::optional<Sample> ParseLine(std::string_view line) {
  std::string_view fields[3];
  if (!SplitThree(line, fields)) return std::nullopt;
  if (fields[0].empty() || fields[1].empty() || fields[2].empty()) return std::nullopt;

  // strtoll/strtod need NUL-terminated input.
  const std::string ts(fields[0]);
  const std::string val(fields[2]);
  char* end = nullptr;

  errno = 0;
  const long long timestamp = std::strtoll(ts.c_str(), &end, 10);
  if (errno != 0 || end != ts.c_str() + ts.size()) return std::nullopt;

  errno = 0;
  const double value = std::strtod(val.c_str(), &end);
  if (errno != 0 || end != val.c_str() + val.size() || !std::isfinite(value)) return std::nullopt;

  return Sample{timestamp, std::string(fields[1]), value};
}

std::map<std::string, Stats> Summarize(const std::vector<Sample>& samples) {
  std::map<std::string, Stats> result;
  for (const Sample& s : samples) {
    Stats& st = result[s.sensor];
    if (st.count == 0) {
      st.min = st.max = s.value;
    } else {
      st.min = std::min(st.min, s.value);
      st.max = std::max(st.max, s.value);
    }
    ++st.count;
    // Running mean avoids overflow on large inputs.
    st.mean += (s.value - st.mean) / static_cast<double>(st.count);
  }
  return result;
}

}  // namespace telemetry
