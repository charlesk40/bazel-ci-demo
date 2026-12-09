"""End-to-end test: the Python analyzer drives the C++ telemetry_cli.

Bazel builds the C++ binary and stages it (plus the sample CSV) in this test's
runfiles; their paths arrive as command-line arguments from the BUILD file.
"""

import sys
import unittest

from python.analyzer import analyzer

CLI_PATH, CSV_PATH = sys.argv[1], sys.argv[2]


class IntegrationTest(unittest.TestCase):
    def test_cli_summary_feeds_analyzer(self):
        summary = analyzer.parse_summary(analyzer.run_cli(CLI_PATH, CSV_PATH))

        self.assertEqual(set(summary), {"pressure_kpa", "temp_c", "voltage_v"})
        self.assertEqual(summary["temp_c"].count, 4)
        self.assertAlmostEqual(summary["temp_c"].mean, 22.375, places=3)

        anomalies = analyzer.find_anomalies(summary)
        self.assertEqual([a.sensor for a in anomalies], ["voltage_v"])
        self.assertIn("below limit 24", anomalies[0].reason)


if __name__ == "__main__":
    unittest.main(argv=sys.argv[:1])
