package telemetry.report;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/**
 * End-to-end test: the Java report server runs the real C++ telemetry_cli on the sample CSV.
 * Bazel builds the C++ binary and passes runfiles paths as system properties (see BUILD.bazel).
 */
@RunWith(JUnit4.class)
public class ReportServerTest {

  private final HttpClient http = HttpClient.newHttpClient();
  private ReportServer server;

  private static Path property(String name) {
    return Path.of(System.getProperty(name));
  }

  private void start(Path csv) throws Exception {
    server =
        new ReportServer(
            0,
            ReportServer.fromFiles(
                property("telemetry.cli"), csv, property("telemetry.limits")));
    server.start();
  }

  @After
  public void stop() throws Exception {
    if (server != null) {
      server.stop();
    }
  }

  private HttpResponse<String> send(String method, String path) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + server.port() + path))
            .method(method, HttpRequest.BodyPublishers.noBody())
            .build();
    return http.send(request, HttpResponse.BodyHandlers.ofString());
  }

  @Test
  public void summaryOfSampleData() throws Exception {
    start(property("telemetry.csv"));
    HttpResponse<String> r = send("GET", "/summary");

    assertEquals(200, r.statusCode());
    assertTrue(r.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
    String body = r.body();
    assertTrue(body, body.contains(
        "{\"sensor\":\"temp_c\",\"count\":4,\"min\":20.5,\"max\":25,\"mean\":22.375}"));
    assertTrue(body, body.endsWith(
        "\"anomalies\":[{\"sensor\":\"voltage_v\",\"reason\":\"min 22.8 below limit 24\"}]}\n"));
  }

  @Test
  public void emptyCsvGivesEmptyReport() throws Exception {
    Path empty = Files.createTempFile("telemetry", ".csv");
    start(empty);
    HttpResponse<String> r = send("GET", "/summary");
    assertEquals(200, r.statusCode());
    assertEquals("{\"sensors\":[],\"anomalies\":[]}\n", r.body());
  }

  @Test
  public void healthzMethodAndNotFound() throws Exception {
    start(property("telemetry.csv"));
    assertEquals("ok\n", send("GET", "/healthz").body());
    assertEquals(405, send("POST", "/summary").statusCode());
    assertEquals(404, send("GET", "/nope").statusCode());
  }
}
