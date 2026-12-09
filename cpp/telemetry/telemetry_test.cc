#include "cpp/telemetry/telemetry.h"

#include <gtest/gtest.h>

namespace telemetry {
namespace {

TEST(ParseLineTest, ParsesValidLine) {
  const auto s = ParseLine("1700000000000,temp_c,21.5");
  ASSERT_TRUE(s.has_value());
  EXPECT_EQ(s->timestamp_ms, 1700000000000LL);
  EXPECT_EQ(s->sensor, "temp_c");
  EXPECT_DOUBLE_EQ(s->value, 21.5);
}

TEST(ParseLineTest, TrimsWhitespaceAndCarriageReturn) {
  const auto s = ParseLine(" 42 , voltage_v , 28.1\r");
  ASSERT_TRUE(s.has_value());
  EXPECT_EQ(s->timestamp_ms, 42);
  EXPECT_EQ(s->sensor, "voltage_v");
  EXPECT_DOUBLE_EQ(s->value, 28.1);
}

TEST(ParseLineTest, RejectsHeaderBlankAndMalformedLines) {
  EXPECT_FALSE(ParseLine("timestamp_ms,sensor,value"));
  EXPECT_FALSE(ParseLine(""));
  EXPECT_FALSE(ParseLine("1,temp_c"));            // too few fields
  EXPECT_FALSE(ParseLine("1,temp_c,2,3"));        // too many fields
  EXPECT_FALSE(ParseLine("1,temp_c,abc"));        // bad value
  EXPECT_FALSE(ParseLine("1.5,temp_c,2"));        // bad timestamp
  EXPECT_FALSE(ParseLine("1,,2"));                // empty sensor
  EXPECT_FALSE(ParseLine("1,temp_c,nan"));        // non-finite value
}

TEST(SummarizeTest, ComputesPerSensorStats) {
  const auto summary = Summarize({
      {1, "temp_c", 20.0},
      {2, "temp_c", 30.0},
      {3, "voltage_v", 28.0},
      {4, "temp_c", 25.0},
  });
  ASSERT_EQ(summary.size(), 2u);

  const Stats& t = summary.at("temp_c");
  EXPECT_EQ(t.count, 3u);
  EXPECT_DOUBLE_EQ(t.min, 20.0);
  EXPECT_DOUBLE_EQ(t.max, 30.0);
  EXPECT_DOUBLE_EQ(t.mean, 25.0);

  const Stats& v = summary.at("voltage_v");
  EXPECT_EQ(v.count, 1u);
  EXPECT_DOUBLE_EQ(v.min, 28.0);
  EXPECT_DOUBLE_EQ(v.max, 28.0);
}

TEST(SummarizeTest, EmptyInputGivesEmptySummary) {
  EXPECT_TRUE(Summarize({}).empty());
}

}  // namespace
}  // namespace telemetry
