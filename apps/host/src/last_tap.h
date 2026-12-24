/**
 * @file src/last_tap.h
 * @brief When a tap, click or key last arrived, so that nothing gets in the way of the picture it changes.
 */
#pragma once

#include <atomic>
#include <chrono>

namespace last_tap {
  using clock = std::chrono::steady_clock;

  /// Windows shows what a tap changed 14 to 35 ms after it: the program draws, then two refreshes of a 60 Hz screen.
  constexpr std::chrono::milliseconds PICTURE_DUE {40};

  inline std::atomic<clock::rep> arrived {0};

  inline void note(const clock::time_point now = clock::now()) {
    arrived.store(now.time_since_epoch().count(), std::memory_order_relaxed);
  }

  /// How much longer a changed picture is likely, 0 when no tap came lately.
  inline clock::duration still_due(const clock::time_point now = clock::now()) {
    const auto at = arrived.load(std::memory_order_relaxed);
    if (at == 0) {
      return clock::duration::zero();
    }
    const auto left = clock::time_point {clock::duration {at}} + PICTURE_DUE - now;
    return left > clock::duration::zero() ? left : clock::duration::zero();
  }
}  // namespace last_tap
