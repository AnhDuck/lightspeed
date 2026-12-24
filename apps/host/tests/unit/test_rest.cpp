/**
 * @file tests/unit/test_rest.cpp
 * @brief The encoder's pause while the client's user is in another app.
 */
#include "../tests_common.h"

#include <src/rest.h>
#include <src/thread_safe.h>

#include <atomic>
#include <thread>

using namespace std::literals;

struct RestTest: ::testing::Test {
  safe::mail_t mail = std::make_shared<safe::mail_raw_t>();
  safe::mail_raw_t::event_t<bool> resting = mail->event<bool>("rest"sv);
  safe::mail_raw_t::event_t<bool> idr = mail->event<bool>("idr"sv);
  std::atomic_bool stop {false};

  bool wait() {
    return rest::wait(resting, idr, [this]() {
      return stop.load();
    });
  }
};

TEST_F(RestTest, NobodyRestsUnlessAsked) {
  idr->raise(true);
  EXPECT_FALSE(wait());
  EXPECT_TRUE(idr->peek()) << "the request for a complete picture is still there for the encoder";
  resting->raise(true);
  resting->raise(false);
  EXPECT_FALSE(wait());
}

TEST_F(RestTest, OnlyTheClientComingBackEndsIt) {
  resting->raise(true);
  idr->raise(true);  // asked for before the rest, or for a picture lost on the way
  std::atomic_bool done {false};
  std::thread encoder {[&]() {
    EXPECT_TRUE(wait());
    done = true;
  }};
  std::this_thread::sleep_for(150ms);
  EXPECT_FALSE(done);
  EXPECT_TRUE(resting->peek());
  resting->raise(false);
  idr->raise(true);
  encoder.join();
  EXPECT_TRUE(done);
}

TEST_F(RestTest, TheEndOfTheStreamEndsItToo) {
  resting->raise(true);
  std::thread encoder {[&]() {
    wait();
  }};
  stop = true;
  encoder.join();
  EXPECT_TRUE(resting->peek()) << "a new encoder for another screen rests on";
}
