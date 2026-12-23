"""Makes what people download, from the last release build. Run tools/build.py host --release first.

  python tools/package.py        # ~/scratch/ls-build/package/LightSpeed-PC.zip, and the same unpacked beside it

"Install LightSpeed.cmd" in it installs or updates LightSpeed on this PC. It is also how we install it ourselves.
"""
import shutil
import sys
from pathlib import Path

import daily
from build import HOST_OUT, ROOT

BUILT = Path(HOST_OUT)
OUT = BUILT.parent / "package"
INSTALL = r"""@echo off
title LightSpeed
if not exist "%~dp0setup\install-host.ps1" (
  echo Unpack the whole zip first: right-click it and choose "Extract All". Then start this file again from the new folder.
  pause & exit /b 1
)
echo Installing LightSpeed. Windows asks for permission once.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0setup\install-host.ps1"
if errorlevel 1 (echo LightSpeed was not installed.) else (echo LightSpeed is ready. You will find it in the Start menu.)
pause
"""
README = """LightSpeed for Windows

1. Start "Install LightSpeed.cmd". Windows may warn that it doesn't know the program: choose "More info", then "Run anyway".
   Windows then asks for permission once.
2. Your browser opens LightSpeed's own page. It warns about the certificate, because the page is on your own PC and not on
   the internet: choose "Advanced", then "Continue". Choose a name and password for the page.
3. Open LightSpeed on your phone on the same Wi-Fi and tap this PC. Type the number it shows on the page, under "PIN".

Update: start "Install LightSpeed.cmd" of the new version. Settings and paired phones stay.
Remove: Windows Settings, Apps, Installed apps, LightSpeed. That removes its settings and paired phones too.

Free software under the GPL-3.0, see LICENSE.txt. The source code is where you got this file.
"""


def main():
    if not (BUILT / "sunshine.exe").exists():
        sys.exit(f"{BUILT} has no sunshine.exe. Run: python tools/build.py host --release")
    if daily.is_daily(BUILT / "sunshine.exe"):
        sys.exit(f"{BUILT} holds a day-to-day build, which is slower. Run: python tools/build.py host --release")
    folder = OUT / "LightSpeed-PC"
    if folder.exists():
        shutil.rmtree(folder)
    (folder / "tools").mkdir(parents=True)
    (folder / "setup").mkdir()
    shutil.copy2(BUILT / "sunshine.exe", folder)
    for part in (BUILT / "tools").iterdir():
        if part.suffix in (".exe", ".dll"):
            shutil.copy2(part, folder / "tools")
    shutil.copytree(BUILT / "assets", folder / "assets")  # follows the link to the shaders
    for script in ("install-host.ps1", "swap-program.ps1"):
        shutil.copy2(ROOT / "tools" / script, folder / "setup")
    shutil.copy2(ROOT / "apps/host/LICENSE", folder / "LICENSE.txt")
    shutil.copy2(ROOT / "apps/host/NOTICE", folder / "NOTICE.txt")
    for name, text in ("Install LightSpeed.cmd", INSTALL), ("README.txt", README):
        (folder / name).write_text(text, encoding="ascii", newline="\r\n")
    made = shutil.make_archive(str(folder), "zip", OUT, folder.name)
    print(f"{made}  {Path(made).stat().st_size / 1e6:.0f} MB")


if __name__ == "__main__":
    main()
