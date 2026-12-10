package telemetry.report;

import java.util.ArrayList;
import java.util.List;

/** Per-sensor statistics, as printed by //cpp/telemetry:telemetry_cli. */
public record SensorStats(String sensor, long count, double min, double max, double mean) {

  /**
   * Parses telemetry_cli output: one tab-separated "sensor, count, min, max, mean" row per
   * sensor. Blank lines are ignored.
   */
  public static List<SensorStats> parse(String summary) {
    List<SensorStats> result = new ArrayList<>();
    String[] lines = summary.split("\n", -1);
    for (int i = 0; i < lines.length; i++) {
      String line = lines[i];
      if (line.isBlank()) {
        continue;
      }
      String[] f = line.split("\t", -1);
      if (f.length != 5) {
        throw new IllegalArgumentException(
            "line " + (i + 1) + ": expected 5 tab-separated fields, got " + f.length);
      }
      result.add(
          new SensorStats(
              f[0],
              Long.parseLong(f[1]),
              Double.parseDouble(f[2]),
              Double.parseDouble(f[3]),
              Double.parseDouble(f[4])));
    }
    return result;
  }
}
