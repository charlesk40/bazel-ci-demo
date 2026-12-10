package telemetry.report;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/** Runs the C++ //cpp/telemetry:telemetry_cli on a CSV file. */
public final class TelemetryCli {

  private final Path binary;

  public TelemetryCli(Path binary) {
    this.binary = binary;
  }

  /** Returns telemetry_cli's summary of the CSV (empty if the file has no valid readings). */
  public String summarize(Path csv) throws IOException, InterruptedException {
    Process p = new ProcessBuilder(binary.toString()).redirectInput(csv.toFile()).start();
    // Outputs are a few lines per sensor, far below pipe buffer sizes.
    String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    String err = new String(p.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
    if (!p.waitFor(30, TimeUnit.SECONDS)) {
      p.destroyForcibly();
      throw new IOException("telemetry_cli timed out");
    }
    // telemetry_cli exits 1 when no line could be parsed (e.g. an empty file).
    if (p.exitValue() == 1 && out.isEmpty()) {
      return "";
    }
    if (p.exitValue() != 0) {
      throw new IOException("telemetry_cli exited " + p.exitValue() + ": " + err.strip());
    }
    return out;
  }
}
