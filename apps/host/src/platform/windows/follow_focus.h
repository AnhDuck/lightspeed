/**
 * @file src/platform/windows/follow_focus.h
 * @brief LightSpeed: tells the client where the active window and pointer are, so a small screen can
 *        frame what is being worked on instead of showing a whole ultrawide.
 */
#pragma once

#include "src/input.h"

#include <chrono>
#include <cstdint>
#include <optional>
#include <string>
#include <vector>

#include <windows.h>

namespace platf::follow_focus {

  /// Control message number, both ways. Client to host: one byte, 1 to follow the active window and
  /// 0 not to. Host to client: view_t. Must match LS_FOLLOW_FOCUS_PTYPE in the client's ControlStream.c.
  constexpr std::uint16_t packet_type = 0x3003;

  /// Client to host: one byte, the position in the list of the monitor to show. Host to client: one
  /// byte for the monitor being shown (255 if none), then each name as a length byte and UTF-8, then
  /// a 255 byte and the shown monitor's width and height in pixels as 16-bit little-endian numbers.
  /// Must match LS_MONITORS_PTYPE in the client's ControlStream.c.
  constexpr std::uint16_t monitors_packet_type = 0x3004;
  constexpr std::size_t max_monitors_payload = 512;

#pragma pack(push, 1)

  /// A rectangle on the streamed picture; 0 to 65535 spans the picture, whatever its resolution.
  struct area_t {
    std::uint16_t left, top, width, height;
    bool operator==(const area_t &) const = default;
  };

  struct view_t {
    area_t screen;  ///< The monitor, without any black bars the encoder added
    area_t window;  ///< The active window, or the whole monitor when there isn't one
    std::uint16_t pointer_x, pointer_y;
    std::uint8_t pointer_here;  ///< 0 while the pointer is on another monitor
    std::uint32_t window_id;  ///< Changes when a different window becomes active
    bool operator==(const view_t &) const = default;
  };

#pragma pack(pop)

  /// The monitor with the active window, by device name. Nothing when no window is active.
  std::optional<std::string> focused_monitor();

  /// One per session. Not thread-safe; the control thread owns it.
  class tracker_t {
  public:
    /**
     * @param port Where the streamed monitor sits on the desktop and in the picture
     * @return What to tell the client, or nothing if it hasn't changed. Also asks for the capture to
     *         move when the active window has settled on another monitor.
     */
    std::optional<view_t> poll(const input::touch_port_t &port);

    /// @return The message listing the monitors, or nothing if it hasn't changed.
    std::optional<std::string> poll_monitors(const input::touch_port_t &port);

    /// Show the monitor at this place in the list, and stay there until another window becomes active.
    void show_monitor(std::size_t position);

    bool following = true;  ///< Off: report the monitors, but not the active window

  private:
    void follow_to_other_monitor(HMONITOR monitor);

    std::vector<std::string> monitors;  ///< Device names, in the order the client was told
    std::string last_monitors;
    std::optional<HWND> stay_while_active;

    std::optional<view_t> last_sent;
    HWND window = nullptr;  ///< Last real window; menus and the taskbar don't replace it
    HMONITOR elsewhere = nullptr;  ///< Other monitor the active window is on
    std::chrono::steady_clock::time_point elsewhere_since;
    bool asked_to_move = false;
  };

}  // namespace platf::follow_focus
