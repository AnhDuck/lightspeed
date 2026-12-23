/**
 * @file src/platform/windows/follow_focus.cpp
 */
#include "follow_focus.h"

#include "misc.h"
#include "src/globals.h"
#include "src/logging.h"
#include "src/platform/common.h"
#include "src/utility.h"

#include <algorithm>
#include <cmath>
#include <map>
#include <string_view>

#include <dwmapi.h>

using namespace std::literals;

namespace platf::follow_focus {
  namespace {
    // Long enough that a dialog flashing up on another monitor doesn't move the stream.
    constexpr auto settle_time = 400ms;

    /// Taskbar, menus, tooltips, Alt+Tab: they take focus for a moment without being what the user works in.
    bool is_passing_through(HWND hwnd) {
      wchar_t name[64] {};
      GetClassNameW(hwnd, name, 64);
      const std::wstring_view cls {name};
      return cls == L"Shell_TrayWnd"sv || cls == L"Shell_SecondaryTrayWnd"sv || cls == L"#32768"sv ||
             cls == L"XamlExplorerHostIslandWindow"sv || cls == L"ForegroundStaging"sv ||
             cls == L"MultitaskingViewFrame"sv || cls == L"TopLevelWindowForOverflowXamlIsland"sv;
    }

    bool is_desktop(HWND hwnd) {
      wchar_t name[64] {};
      GetClassNameW(hwnd, name, 64);
      const std::wstring_view cls {name};
      return cls == L"Progman"sv || cls == L"WorkerW"sv;
    }

    bool window_rect(HWND hwnd, RECT &out) {
      // Leaves out the invisible resize border that GetWindowRect includes
      return SUCCEEDED(DwmGetWindowAttribute(hwnd, DWMWA_EXTENDED_FRAME_BOUNDS, &out, sizeof(out))) || GetWindowRect(hwnd, &out);
    }

    /// The window being worked in, including the main window behind a dialog.
    std::optional<RECT> work_area(HWND hwnd) {
      RECT area;
      if (!hwnd || is_desktop(hwnd) || IsIconic(hwnd) || !window_rect(hwnd, area)) {
        return std::nullopt;
      }
      const HWND owner = GetAncestor(hwnd, GA_ROOTOWNER);
      RECT owner_area;
      if (owner && owner != hwnd && IsWindowVisible(owner) && !IsIconic(owner) && window_rect(owner, owner_area) &&
          MonitorFromWindow(owner, MONITOR_DEFAULTTONEAREST) == MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST)) {
        UnionRect(&area, &area, &owner_area);
      }
      return area;
    }

    /// The window of an admin prompt or the sign-in screen. Those run on a desktop of their own, where
    /// GetForegroundWindow() sees nothing. Only the installed program may look there.
    HWND secure_window() {
      const HDESK desktop = OpenInputDesktop(0, FALSE, DESKTOP_READOBJECTS | DESKTOP_ENUMERATE);
      if (!desktop) {
        return nullptr;
      }
      HWND found = nullptr;
      EnumDesktopWindows(desktop, [](HWND hwnd, LPARAM out) -> BOOL {
        MONITORINFO info {sizeof(info)};
        RECT area;
        if (IsWindowVisible(hwnd) && window_rect(hwnd, area) && GetMonitorInfoW(MonitorFromRect(&area, MONITOR_DEFAULTTONEAREST), &info)) {
          // Not the dimmed background behind it, and not the small language label in the corner
          const auto width = area.right - area.left, height = area.bottom - area.top;
          if (width >= 300 && height >= 200 && width < (info.rcMonitor.right - info.rcMonitor.left) * 0.8) {
            *reinterpret_cast<HWND *>(out) = hwnd;
            return FALSE;
          }
        }
        return TRUE;
      }, reinterpret_cast<LPARAM>(&found));
      CloseDesktop(desktop);
      return found;
    }

    /// The monitor the client is watching.
    HMONITOR monitor_of(const input::touch_port_t &port) {
      // The port counts from the desktop's top-left corner; Windows counts from the primary monitor.
      const POINT inside {port.offset_x + GetSystemMetrics(SM_XVIRTUALSCREEN) + 1, port.offset_y + GetSystemMetrics(SM_YVIRTUALSCREEN) + 1};
      return MonitorFromPoint(inside, MONITOR_DEFAULTTONULL);
    }

    /// The names people know their monitors by, such as "LG FHD", by device name.
    std::map<std::wstring, std::string> friendly_names() {
      std::map<std::wstring, std::string> names;
      UINT32 path_count = 0, mode_count = 0;
      if (GetDisplayConfigBufferSizes(QDC_ONLY_ACTIVE_PATHS, &path_count, &mode_count) != ERROR_SUCCESS) {
        return names;
      }
      std::vector<DISPLAYCONFIG_PATH_INFO> paths(path_count);
      std::vector<DISPLAYCONFIG_MODE_INFO> modes(mode_count);
      if (QueryDisplayConfig(QDC_ONLY_ACTIVE_PATHS, &path_count, paths.data(), &mode_count, modes.data(), nullptr) != ERROR_SUCCESS) {
        return names;
      }
      paths.resize(path_count);
      for (const auto &path : paths) {
        DISPLAYCONFIG_SOURCE_DEVICE_NAME source {};
        source.header = {DISPLAYCONFIG_DEVICE_INFO_GET_SOURCE_NAME, sizeof(source), path.sourceInfo.adapterId, path.sourceInfo.id};
        DISPLAYCONFIG_TARGET_DEVICE_NAME target {};
        target.header = {DISPLAYCONFIG_DEVICE_INFO_GET_TARGET_NAME, sizeof(target), path.targetInfo.adapterId, path.targetInfo.id};
        if (DisplayConfigGetDeviceInfo(&source.header) == ERROR_SUCCESS && DisplayConfigGetDeviceInfo(&target.header) == ERROR_SUCCESS) {
          names[source.viewGdiDeviceName] = to_utf8(target.monitorFriendlyDeviceName);
        }
      }
      return names;
    }

    void show(const std::string &device_name) {
      BOOST_LOG(::info) << "Moving the stream to "sv << device_name;
      mail::man->event<display_request_t>(mail::switch_display)->raise(display_request_t {device_name});
    }
  }  // namespace

  std::optional<std::string> focused_monitor() {
    HWND active = GetForegroundWindow();
    if (!active) {
      active = secure_window();
    }
    MONITORINFOEXW monitor {};
    monitor.cbSize = sizeof(monitor);
    if (!active || is_passing_through(active) || is_desktop(active) || IsIconic(active) ||
        !GetMonitorInfoW(MonitorFromWindow(active, MONITOR_DEFAULTTONEAREST), &monitor)) {
      return std::nullopt;
    }
    return to_utf8(monitor.szDevice);
  }

  std::optional<view_t> tracker_t::poll(const input::touch_port_t &port) {
    if (!port || !following) {
      return std::nullopt;
    }

    const HMONITOR streamed = monitor_of(port);
    MONITORINFO info {sizeof(info)};
    if (!streamed || !GetMonitorInfoW(streamed, &info)) {
      return std::nullopt;
    }
    const RECT &screen = info.rcMonitor;

    HWND active = GetForegroundWindow();
    if (!active) {
      active = secure_window();
    }
    if (!active || !is_passing_through(active)) {
      window = active;
    }
    if (stay_while_active && *stay_while_active != window) {
      stay_while_active.reset();
    }

    RECT area = screen;
    if (const auto found = work_area(window)) {
      const HMONITOR on = MonitorFromWindow(window, MONITOR_DEFAULTTONEAREST);
      if (on != streamed) {
        if (!stay_while_active) {
          follow_to_other_monitor(on);
        }
      } else {
        elsewhere = nullptr;
        RECT visible;
        if (IntersectRect(&visible, &*found, &screen)) {
          area = visible;
        }
      }
    }

    const auto to_picture = [](double value, double size) {
      return static_cast<std::uint16_t>(std::clamp(std::lround(value / size * 65535.0), 0L, 65535L));
    };
    const double scale = 1.0 / port.scalar_inv;
    const auto x = [&](LONG at) {
      return to_picture((at - screen.left) * scale + port.client_offsetX, port.width);
    };
    const auto y = [&](LONG at) {
      return to_picture((at - screen.top) * scale + port.client_offsetY, port.height);
    };
    const auto to_area = [&](const RECT &r) {
      return area_t {x(r.left), y(r.top), static_cast<std::uint16_t>(x(r.right) - x(r.left)), static_cast<std::uint16_t>(y(r.bottom) - y(r.top))};
    };

    view_t now {};
    now.screen = to_area(screen);
    now.window = to_area(area);
    POINT pointer;
    if (GetCursorPos(&pointer) && PtInRect(&screen, pointer)) {
      now.pointer_here = 1;
      now.pointer_x = x(pointer.x);
      now.pointer_y = y(pointer.y);
    }
    now.window_id = static_cast<std::uint32_t>(reinterpret_cast<std::uintptr_t>(window));

    if (last_sent == now) {
      return std::nullopt;
    }
    last_sent = now;
    return now;
  }

  void tracker_t::follow_to_other_monitor(HMONITOR monitor) {
    const auto now = std::chrono::steady_clock::now();
    if (monitor != elsewhere) {
      elsewhere = monitor;
      elsewhere_since = now;
      asked_to_move = false;
      return;
    }
    if (asked_to_move || now - elsewhere_since < settle_time) {
      return;
    }
    asked_to_move = true;  // once per move, so a monitor that can't be captured isn't retried forever

    MONITORINFOEXW target {};
    target.cbSize = sizeof(target);
    if (!GetMonitorInfoW(monitor, &target)) {
      return;
    }
    show(to_utf8(target.szDevice));
  }

  std::optional<std::string> tracker_t::poll_monitors(const input::touch_port_t &port) {
    if (!port) {
      return std::nullopt;
    }

    struct found_t {
      HMONITOR handle;
      RECT area;
      std::wstring device;
    };

    std::vector<found_t> found;
    EnumDisplayMonitors(nullptr, nullptr, [](HMONITOR handle, HDC, LPRECT, LPARAM out) -> BOOL {
      MONITORINFOEXW info {};
      info.cbSize = sizeof(info);
      if (GetMonitorInfoW(handle, &info)) {
        reinterpret_cast<std::vector<found_t> *>(out)->push_back({handle, info.rcMonitor, info.szDevice});
      }
      return TRUE;
    }, reinterpret_cast<LPARAM>(&found));
    // In the order they stand on the desk
    std::sort(found.begin(), found.end(), [](const found_t &a, const found_t &b) {
      return std::pair {a.area.left, a.area.top} < std::pair {b.area.left, b.area.top};
    });

    const auto streamed = monitor_of(port);
    const auto names = friendly_names();
    std::string message(1, static_cast<char>(0xFF)), size;
    monitors.clear();
    for (const auto &monitor : found) {
      const auto known = names.find(monitor.device);
      auto name = known != names.end() && !known->second.empty() ? known->second : "Monitor " + std::to_string(monitors.size() + 1);
      name.resize(std::min<std::size_t>(name.size(), 60));
      if (message.size() + 1 + name.size() + 5 > max_monitors_payload) {
        break;
      }
      if (monitor.handle == streamed) {
        message[0] = static_cast<char>(monitors.size());
        const auto width = monitor.area.right - monitor.area.left;
        const auto height = monitor.area.bottom - monitor.area.top;
        size = {static_cast<char>(0xFF), static_cast<char>(width), static_cast<char>(width >> 8), static_cast<char>(height), static_cast<char>(height >> 8)};
      }
      monitors.push_back(to_utf8(monitor.device));
      message += static_cast<char>(name.size());
      message += name;
    }
    message += size;
    if (message == last_monitors) {
      return std::nullopt;
    }
    last_monitors = message;
    return message;
  }

  void tracker_t::show_monitor(std::size_t position) {
    if (position < monitors.size()) {
      stay_while_active = window;
      show(monitors[position]);
    }
  }

}  // namespace platf::follow_focus
