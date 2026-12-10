package telemetry.report;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.eclipse.jetty.http.HttpHeader;
import org.eclipse.jetty.io.Content;
import org.eclipse.jetty.server.Handler;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.util.Callback;

/**
 * HTTP report API on embedded Jetty.
 *
 * <ul>
 *   <li>GET /summary: per-sensor stats and anomalies for the telemetry CSV, as JSON
 *   <li>GET /healthz: liveness check
 * </ul>
 *
 * <p>Each /summary request re-reads the CSV, so it reflects newly ingested readings.
 *
 * <pre>
 * bazel run //java/telemetry/report:report_server -- --port=8081 \
 *   --cli=$PWD/bazel-bin/cpp/telemetry/telemetry_cli \
 *   --csv=$PWD/data/sample_telemetry.csv --limits=$PWD/data/sensor_limits.csv
 * </pre>
 */
public final class ReportServer {

  /** Produces the current report as JSON. */
  @FunctionalInterface
  public interface ReportSource {
    String json() throws Exception;
  }

  private final Server server;

  public ReportServer(int port, ReportSource source) {
    server = new Server(port);
    server.setHandler(new ReportHandler(source));
  }

  /** Report source that runs telemetry_cli on the CSV and checks the result against limits. */
  public static ReportSource fromFiles(Path cli, Path csv, Path limitsFile) {
    TelemetryCli telemetryCli = new TelemetryCli(cli);
    return () ->
        Report.build(SensorStats.parse(telemetryCli.summarize(csv)), Limits.load(limitsFile))
            .toJson();
  }

  public void start() throws Exception {
    server.start();
  }

  public void stop() throws Exception {
    server.stop();
  }

  /** The port actually bound (useful when started with port 0). */
  public int port() {
    return ((ServerConnector) server.getConnectors()[0]).getLocalPort();
  }

  private static final class ReportHandler extends Handler.Abstract {
    private final ReportSource source;

    ReportHandler(ReportSource source) {
      this.source = source;
    }

    @Override
    public boolean handle(Request request, Response response, Callback callback) {
      switch (Request.getPathInContext(request)) {
        case "/healthz" -> respond(response, callback, 200, "text/plain", "ok\n");
        case "/summary" -> {
          if (!"GET".equals(request.getMethod())) {
            response.getHeaders().put(HttpHeader.ALLOW, "GET");
            respond(response, callback, 405, "text/plain", "use GET\n");
          } else {
            try {
              respond(response, callback, 200, "application/json", source.json() + "\n");
            } catch (Exception e) {
              respond(response, callback, 500, "text/plain", "report failed: " + e.getMessage() + "\n");
            }
          }
        }
        default -> {
          return false; // Jetty responds 404
        }
      }
      return true;
    }

    private static void respond(
        Response response, Callback callback, int status, String type, String body) {
      response.setStatus(status);
      response.getHeaders().put(HttpHeader.CONTENT_TYPE, type + "; charset=utf-8");
      Content.Sink.write(response, true, body, callback);
    }
  }

  public static void main(String[] args) throws Exception {
    Map<String, String> flags = new HashMap<>();
    for (String arg : args) {
      if (!arg.startsWith("--") || !arg.contains("=")) {
        throw new IllegalArgumentException("expected --name=value, got " + arg);
      }
      int eq = arg.indexOf('=');
      flags.put(arg.substring(2, eq), arg.substring(eq + 1));
    }
    int port = Integer.parseInt(flags.getOrDefault("port", "8081"));
    Path cli = Path.of(required(flags, "cli"));
    Path csv = Path.of(required(flags, "csv"));
    Path limits = Path.of(required(flags, "limits"));

    ReportServer server = new ReportServer(port, fromFiles(cli, csv, limits));
    server.start();
    System.out.println("report server listening on :" + server.port() + ", reading " + csv);
    server.server.join();
  }

  private static String required(Map<String, String> flags, String name) {
    String value = flags.get(name);
    if (value == null) {
      throw new IllegalArgumentException("missing --" + name + "=...");
    }
    return value;
  }
}
