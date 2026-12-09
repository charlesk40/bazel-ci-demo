import unittest

from python.analyzer import analyzer


class ParseSummaryTest(unittest.TestCase):
    def test_parses_rows(self):
        summary = analyzer.parse_summary("temp_c\t3\t20.000\t30.000\t25.000\nvoltage_v\t1\t28.0\t28.0\t28.0\n")
        self.assertEqual(set(summary), {"temp_c", "voltage_v"})
        self.assertEqual(summary["temp_c"].count, 3)
        self.assertEqual(summary["temp_c"].max, 30.0)

    def test_ignores_blank_lines(self):
        self.assertEqual(len(analyzer.parse_summary("\n\ntemp_c\t1\t1\t1\t1\n\n")), 1)

    def test_rejects_malformed_rows(self):
        with self.assertRaisesRegex(ValueError, "line 1"):
            analyzer.parse_summary("temp_c\t1\t2\n")


class FindAnomaliesTest(unittest.TestCase):
    def _summary(self, sensor, lo, hi):
        return {sensor: analyzer.SensorSummary(sensor, 2, lo, hi, (lo + hi) / 2)}

    def test_within_limits(self):
        self.assertEqual(analyzer.find_anomalies(self._summary("temp_c", 10, 50)), [])

    def test_limits_are_inclusive(self):
        self.assertEqual(analyzer.find_anomalies(self._summary("voltage_v", 24, 32)), [])

    def test_flags_low_and_high(self):
        reasons = [a.reason for a in analyzer.find_anomalies(self._summary("voltage_v", 22.5, 33))]
        self.assertEqual(len(reasons), 2)
        self.assertIn("below", reasons[0])
        self.assertIn("above", reasons[1])

    def test_flags_unknown_sensor(self):
        anomalies = analyzer.find_anomalies(self._summary("mystery", 0, 1))
        self.assertEqual(anomalies, [analyzer.Anomaly("mystery", "no limits configured")])

    def test_custom_limits(self):
        limits = {"temp_c": (0, 40)}
        self.assertEqual(len(analyzer.find_anomalies(self._summary("temp_c", 10, 50), limits)), 1)


if __name__ == "__main__":
    unittest.main()
