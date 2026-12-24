/**
 * @file tests/unit/test_last_tap.cpp
 * @brief How long after a tap its picture is waited for.
 */
#include "../tests_common.h"

#include <src/last_tap.h>

using namespace std::chrono_literals;

TEST(LastTap, NothingIsDueBeforeTheFirstTap) {
  last_tap::arrived = 0;
  EXPECT_EQ(last_tap::still_due(), 0ns);
}

TEST(LastTap, APictureIsDueForAShortWhile) {
  const last_tap::clock::time_point tap {1h};
  last_tap::note(tap);
  EXPECT_EQ(last_tap::still_due(tap), last_tap::PICTURE_DUE);
  EXPECT_EQ(last_tap::still_due(tap + 30ms), 10ms);
  EXPECT_EQ(last_tap::still_due(tap + 40ms), 0ns);
  EXPECT_EQ(last_tap::still_due(tap + 1min), 0ns);
}

TEST(LastTap, TheLatestTapCounts) {
  const last_tap::clock::time_point tap {1h};
  last_tap::note(tap);
  last_tap::note(tap + 35ms);
  EXPECT_EQ(last_tap::still_due(tap + 45ms), 30ms);
}
