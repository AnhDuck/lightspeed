/**
 * @file src/rest.h
 * @brief LightSpeed: a client whose user is in another app keeps its connection and rests. Until it is back, no picture
 *        and no sound is encoded or sent. The screen is still captured, which keeps it on.
 */
#pragma once

#include <chrono>
#include <cstdint>

namespace rest {
  /// Control message number, client to host: one byte, 1 to rest and 0 to go on, beginning with a complete picture.
  /// Must match LS_REST_PTYPE in the client's ControlStream.c. A program that doesn't know it goes on sending, which tells the client.
  constexpr std::uint16_t packet_type = 0x3005;

  /**
   * @brief Holds the encoding thread for as long as the client rests.
   * @param resting Raised with true to rest, with false to go on
   * @param idr Raised after `resting` is over, so that this returns at once. Requests during the rest are dropped: the
   *        caller begins with a complete picture anyway
   * @param stop Whether there is something else to do
   * @return Whether it rested
   */
  template<class Event, class Stop>
  bool wait(Event &resting, Event &idr, Stop &&stop) {
    bool rested = false;
    while (resting->peek() && !stop()) {
      idr->pop(std::chrono::milliseconds {50});
      rested = true;
    }
    return rested;
  }
}  // namespace rest
