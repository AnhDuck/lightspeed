/**
 * @file tests/unit/test_router_push.cpp
 * @brief Test the answers to our app's waves of tiny packets.
 */
#include "../tests_common.h"

#include <src/router_push.h>

namespace {
  using boost::asio::ip::udp;

  struct RouterPush: testing::Test {
    boost::asio::io_context io;
    udp::endpoint here {boost::asio::ip::address_v4::loopback(), 0};
    udp::socket phone {io, here};

    /// How many packets come back, with nothing in them.
    int answers_to(router_push::answers_t &pc, std::string_view packet, int times) {
      const udp::endpoint there {here.address(), pc.port()};
      for (int i = 0; i < times; ++i) {
        phone.send_to(boost::asio::buffer(packet), there);
      }
      std::this_thread::sleep_for(std::chrono::milliseconds {300});
      int count = 0;
      std::array<char, 64> got {};
      while (phone.available() > 0) {
        const auto size = phone.receive(boost::asio::buffer(got));
        EXPECT_EQ(std::string(size, '\0'), std::string(got.data(), size));
        ++count;
      }
      return count;
    }
  };
}  // namespace

TEST_F(RouterPush, AnswersAsManyAsCame) {
  router_push::answers_t pc {here, [](const auto &) { return true; }};
  ASSERT_FALSE(pc.failed);
  EXPECT_EQ(answers_to(pc, "LSPUSH", 31), 0);
  EXPECT_EQ(answers_to(pc, "LSPUSH", 1), 32);
  EXPECT_EQ(answers_to(pc, "LSPUSH", 64), 64);
}

TEST_F(RouterPush, StaysSilentToAnythingElse) {
  router_push::answers_t pc {here, [](const auto &) { return true; }};
  EXPECT_EQ(answers_to(pc, std::string_view {"\0\0\0\0\0\0", 6}, 64), 0);
  EXPECT_EQ(answers_to(pc, "LSPUSH, and more than fits", 64), 0);
  EXPECT_EQ(answers_to(pc, "LSPUSH", 32), 32);
}

TEST_F(RouterPush, StaysSilentToStrangers) {
  router_push::answers_t pc {here, [](const auto &) { return false; }};
  EXPECT_EQ(answers_to(pc, "LSPUSH", 64), 0);
}

TEST_F(RouterPush, SaysWhenThePortIsTaken) {
  router_push::answers_t first {here, [](const auto &) { return true; }};
  router_push::answers_t second {udp::endpoint {here.address(), first.port()}, [](const auto &) { return true; }};
  EXPECT_TRUE(second.failed);
}
