package telemetry.report;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Sensor statistics plus the anomalies found by checking them against limits. */
public record Report(List<SensorStats> sensors, List<Report.Anomaly> anomalies) {

  public record Anomaly(String sensor, String reason) {}

  /**
   * Flags sensors outside their limits, with the same rules and messages as the Python analyzer
   * (python/analyzer/analyzer.py): min below low, max above high, or no limits configured.
   */
  public static Report build(List<SensorStats> stats, Limits limits) {
    List<SensorStats> sorted = new ArrayList<>(stats);
    sorted.sort(Comparator.comparing(SensorStats::sensor));
    List<Anomaly> anomalies = new ArrayList<>();
    for (SensorStats s : sorted) {
      Optional<Limits.Range> range = limits.forSensor(s.sensor());
      if (range.isEmpty()) {
        anomalies.add(new Anomaly(s.sensor(), "no limits configured"));
        continue;
      }
      if (s.min() < range.get().low()) {
        anomalies.add(
            new Anomaly(s.sensor(), "min " + num(s.min()) + " below limit " + num(range.get().low())));
      }
      if (s.max() > range.get().high()) {
        anomalies.add(
            new Anomaly(
                s.sensor(), "max " + num(s.max()) + " above limit " + num(range.get().high())));
      }
    }
    return new Report(List.copyOf(sorted), List.copyOf(anomalies));
  }

  /** Renders the report as JSON. */
  public String toJson() {
    StringBuilder b = new StringBuilder("{\"sensors\":[");
    for (int i = 0; i < sensors.size(); i++) {
      SensorStats s = sensors.get(i);
      if (i > 0) {
        b.append(',');
      }
      b.append("{\"sensor\":").append(str(s.sensor()))
          .append(",\"count\":").append(s.count())
          .append(",\"min\":").append(num(s.min()))
          .append(",\"max\":").append(num(s.max()))
          .append(",\"mean\":").append(num(s.mean()))
          .append('}');
    }
    b.append("],\"anomalies\":[");
    for (int i = 0; i < anomalies.size(); i++) {
      Anomaly a = anomalies.get(i);
      if (i > 0) {
        b.append(',');
      }
      b.append("{\"sensor\":").append(str(a.sensor()))
          .append(",\"reason\":").append(str(a.reason()))
          .append('}');
    }
    return b.append("]}").toString();
  }

  /** Shortest plain form: 24.0 -> "24", 22.80 -> "22.8". */
  static String num(double v) {
    return BigDecimal.valueOf(v).stripTrailingZeros().toPlainString();
  }

  static String str(String s) {
    StringBuilder b = new StringBuilder("\"");
    for (char c : s.toCharArray()) {
      switch (c) {
        case '"' -> b.append("\\\"");
        case '\\' -> b.append("\\\\");
        case '\n' -> b.append("\\n");
        case '\t' -> b.append("\\t");
        default -> {
          if (c < 0x20) {
            b.append(String.format("\\u%04x", (int) c));
          } else {
            b.append(c);
          }
        }
      }
    }
    return b.append('"').toString();
  }
}
