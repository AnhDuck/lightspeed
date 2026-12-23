<img src="assets/icon.svg" width="64" height="64" alt="">

# LightSpeed

**In testing.** There is no download yet. The code is here so that GitHub can build and test it.

Your Windows PC on your Android phone or tablet, on screen within a moment of the tap.

LightSpeed is two programs that work together: one runs on the PC, the other is an app. They are forks of
[Vibepollo](https://github.com/Nonary/Vibepollo) and [Artemis](https://github.com/ClassicOldSong/moonlight-android),
so games, controllers, virtual displays and their settings are all still here. If you know those two, you know LightSpeed.

## What is different

- **Connecting is much faster.** The app asks the PC for the picture while its own screen is still opening.
- **It comes back by itself** after Wi-Fi drops.
- **It says what is wrong** when there is no picture, instead of leaving you with a black screen.
- **An experimental interface**, off unless you turn it on in the app's settings. It goes straight to the desktop,
  follows the window you are using, and has floating controls for the keyboard and shortcuts.

How the speed is measured, against which programs and with what result: [docs/speed-to-beat.md](docs/speed-to-beat.md).

## Installing

Once there is a download:

1. **PC:** unpack `LightSpeed-PC.zip` and start `Install LightSpeed.cmd`. Windows asks for permission once. Your browser then
   opens LightSpeed's own page, where you choose a name and a password.
2. **Phone:** install the app, open it on the same Wi-Fi and tap your PC. Type the number it shows on the page of step 1.

To update, do step 1 with the new version; settings and paired phones stay. To remove it, use Windows' list of installed apps.
Controllers in games need [ViGEmBus](https://github.com/nefarius/ViGEmBus/releases/latest), a driver, on the PC. Virtual
displays need Vibepollo's display driver. LightSpeed doesn't install either, and its settings page says when one is missing.

## Will it work for me?

| | |
|---|---|
| Windows 11, Home too | What LightSpeed is made and tested on. Windows 10 should work, but we haven't tried it |
| Android | Tested on a Pixel 7 |
| Linux and macOS as the PC | **Untested.** The code comes from Vibepollo and we can't run it ourselves. Whether you install it is your own decision |
| The app with Vibepollo, Apollo or Sunshine on the PC | Meant to work. The faster connecting needs LightSpeed on the PC |
| Artemis or Moonlight with LightSpeed on the PC | Meant to work |

Don't run LightSpeed on a PC at the same time as Sunshine, Apollo or Vibepollo with the same port. It will tell you and stop.

## Away from home

Use a private network such as [Tailscale](https://tailscale.com) on both devices. Don't open ports on your router for it.

## Building it yourself

On Windows, with [MSYS2](https://www.msys2.org) for the PC program and JDK 21 with the Android SDK and NDK for the app:

```
python tools/build.py host --release
python tools/build.py android --no-install --release
```

First set `LS_MSYS` to where MSYS2 is, such as `C:/msys64`, and `LS_BUILD` to an empty folder outside the project. Set
`LS_JAVA_HOME` too if the JDK isn't found. `python tools/build.py --help` says more. The packages the PC program needs are in
[apps/host/docs/building.md](apps/host/docs/building.md).

`python tools/package.py` makes `LightSpeed-PC.zip` out of the finished PC program.

## Credits and licence

LightSpeed stands on [Moonlight](https://moonlight-stream.org), [Sunshine](https://github.com/LizardByte/Sunshine),
[Apollo](https://github.com/ClassicOldSong/Apollo), Artemis and Vibepollo. [UPSTREAM.md](UPSTREAM.md) says exactly which
versions it was made from. Like them it is free software under the GPL-3.0: [PC program](apps/host/LICENSE),
[app](apps/android/LICENSE.txt).
