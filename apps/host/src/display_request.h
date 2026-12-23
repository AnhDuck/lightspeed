/**
 * @file src/display_request.h
 * @brief LightSpeed: what is sent with mail::switch_display.
 */
#pragma once

#include <string>
#include <utility>

/// A monitor to stream, by name or by its place in the capture list. A negative place restarts the capture where it is.
struct display_request_t {
  int index = -1;
  std::string output {};

  display_request_t(int index):
      index {index} {}

  explicit display_request_t(std::string output):
      output {std::move(output)} {}

  bool restart_only() const {
    return output.empty() && index < 0;
  }
};
