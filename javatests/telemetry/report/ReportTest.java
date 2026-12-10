package telemetry.report;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

@RunWith(JUnit4.class)
public class ReportTest {

  private static final Limits LIMITS =
      Limits.parse(List.of("# comment", "", "temp_c,-40,85", " voltage_v , 24 , 32 "));

  @Test
  public void parsesTelemetryCliOutput() {
    List<SensorStats> stats =
        SensorStats.parse("temp_c\t3\t20.000\t30.000\t25.000\n\nvoltage_v\t1\t28.0\t28.0\t28.0\n");
    assertEquals(
        List.of(
            new SensorStats("temp_c", 3, 20, 30, 25), new SensorStats("voltage_v", 1, 28, 28, 28)),
        stats);
  }

  @Test
  public void rejectsMalformedRows() {
    IllegalArgumentException e =
        assertThrows(IllegalArgumentException.class, () -> SensorStats.parse("temp_c\t1\t2\n"));
    assertTrue(e.getMessage(), e.getMessage().startsWith("line 1"));
  }

  @Test
  public void limitsParseAndValidate() {
    assertEquals(new Limits.Range(24, 32), LIMITS.forSensor("voltage_v").orElseThrow());
    assertTrue(LIMITS.forSensor("pressure_kpa").isEmpty());
    assertThrows(IllegalArgumentException.class, () -> Limits.parse(List.of("temp_c,1")));
    assertThrows(IllegalArgumentException.class, () -> Limits.parse(List.of("temp_c,5,1")));
  }

  @Test
  public void flagsSameAnomaliesAsPythonAnalyzer() {
    Report report =
        Report.build(
            List.of(
                new SensorStats("voltage_v", 2, 22.5, 33, 27.75),
                new SensorStats("temp_c", 2, -40, 85, 22.5), // limits are inclusive
                new SensorStats("mystery", 1, 0, 0, 0)),
            LIMITS);
    assertEquals(
        List.of(
            new Report.Anomaly("mystery", "no limits configured"),
            new Report.Anomaly("voltage_v", "min 22.5 below limit 24"),
            new Report.Anomaly("voltage_v", "max 33 above limit 32")),
        report.anomalies());
  }

  @Test
  public void rendersJson() {
    Report report =
        Report.build(List.of(new SensorStats("voltage_v", 4, 22.8, 28.1, 26.7)), LIMITS);
    assertEquals(
        "{\"sensors\":[{\"sensor\":\"voltage_v\",\"count\":4,\"min\":22.8,\"max\":28.1,"
            + "\"mean\":26.7}],\"anomalies\":[{\"sensor\":\"voltage_v\","
            + "\"reason\":\"min 22.8 below limit 24\"}]}",
        report.toJson());
  }

  @Test
  public void emptySummaryGivesEmptyReport() {
    assertEquals(
        "{\"sensors\":[],\"anomalies\":[]}",
        Report.build(SensorStats.parse(""), LIMITS).toJson());
  }

  @Test
  public void escapesJsonStrings() {
    assertEquals("\"a\\\"b\\\\c\\n\\u0001\"", Report.str("a\"b\\c\n\u0001"));
  }
}
