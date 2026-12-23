"""Tells the day-to-day builds from the release builds, so nobody measures or installs the wrong one.

  python tools/daily.py [sunshine.exe]     # which one is it? Without a file: the ones that are running

build.py host makes a day-to-day build: quick to build, slower to run. Every speed tool calls refuse() first.
"""
import ctypes
import mmap
import sys
from ctypes import wintypes
from pathlib import Path

MARK = b"LIGHTSPEED DAY-TO-DAY BUILD"        # apps/host/cmake/daily/mark.cpp puts it in the program


def is_daily(exe):
    with open(exe, "rb") as f, mmap.mmap(f.fileno(), 0, access=mmap.ACCESS_READ) as data:
        return data.find(MARK) >= 0


def running():
    """The program files of every sunshine.exe running on this PC. Windows doesn't tell us the installed one's: that runs as a
    service. It can't be a day-to-day build, because swap-program.ps1 refuses to install those."""
    k = ctypes.WinDLL("kernel32", use_last_error=True)
    psapi = ctypes.WinDLL("psapi")
    k.OpenProcess.restype = wintypes.HANDLE
    k.OpenProcess.argtypes = [wintypes.DWORD, wintypes.BOOL, wintypes.DWORD]
    k.CloseHandle.argtypes = [wintypes.HANDLE]
    k.QueryFullProcessImageNameW.argtypes = [wintypes.HANDLE, wintypes.DWORD, wintypes.LPWSTR, ctypes.POINTER(wintypes.DWORD)]
    ids, used = (wintypes.DWORD * 8192)(), wintypes.DWORD()
    psapi.EnumProcesses(ids, ctypes.sizeof(ids), ctypes.byref(used))
    found = []
    for pid in ids[:used.value // 4]:
        if process := k.OpenProcess(0x1000, False, pid):        # only its name, nothing else
            name, size = ctypes.create_unicode_buffer(1024), wintypes.DWORD(1024)
            if k.QueryFullProcessImageNameW(process, 0, name, ctypes.byref(size)) and name.value.lower().endswith("\\sunshine.exe"):
                found.append(Path(name.value))
            k.CloseHandle(process)
    return found


def refuse():
    """Stop a speed measurement if a day-to-day build of the PC program is running here, or one of the app is on the phone."""
    if slow := [exe for exe in running() if is_daily(exe)]:
        sys.exit(f"{slow[0]} is a day-to-day build: quick to build, slower to run. Its speed says nothing.\n"
                 "Make the real one with: python tools/build.py host --release --here 'to measure it', then: python tools/dev_host.py restart")
    import phone        # not in the public copy, and neither are the speed tools
    if "-quick" in phone.sh(f"dumpsys package {phone.PKG} | grep -m1 versionName"):
        sys.exit("The app on the phone is a day-to-day build. Its speed says nothing.\n"
                 "Put the real one on it with: python tools/build.py android --release --here 'to measure it'")


if __name__ == "__main__":
    for exe in [Path(sys.argv[1])] if len(sys.argv) > 1 else running():
        print(f"{'day-to-day' if is_daily(exe) else 'release'}: {exe}")
