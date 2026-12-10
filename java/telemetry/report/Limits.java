package telemetry.report;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Safe operating range per sensor, loaded from a "sensor,low,high" file. */
public final class Limits {

  /** Inclusive range. */
  public record Range(double low, double high) {}

  private final Map<String, Range> ranges;

  public Limits(Map<String, Range> ranges) {
    this.ranges = Map.copyOf(ranges);
  }

  public Optional<Range> forSensor(String sensor) {
    return Optional.ofNullable(ranges.get(sensor));
  }

  public static Limits load(Path file) throws IOException {
    return parse(Files.readAllLines(file));
  }

  /** Parses "sensor,low,high" lines; blank lines and lines starting with '#' are ignored. */
  public static Limits parse(List<String> lines) {
    Map<String, Range> ranges = new LinkedHashMap<>();
    for (int i = 0; i < lines.size(); i++) {
      String line = lines.get(i).strip();
      if (line.isEmpty() || line.startsWith("#")) {
        continue;
      }
      String[] f = line.split(",", -1);
      if (f.length != 3 || f[0].isBlank()) {
        throw new IllegalArgumentException("line " + (i + 1) + ": expected sensor,low,high");
      }
      double low = Double.parseDouble(f[1].strip());
      double high = Double.parseDouble(f[2].strip());
      if (low > high) {
        throw new IllegalArgumentException("line " + (i + 1) + ": low is greater than high");
      }
      ranges.put(f[0].strip(), new Range(low, high));
    }
    return new Limits(ranges);
  }
}
