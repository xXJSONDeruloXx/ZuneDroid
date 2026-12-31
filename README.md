# ZuneDroid

Boot the original **Zune 30** and **Zune HD** firmware on an ARM64 Android device. A local QEMU process emulates the hardware. The screens below are captures from a Retroid Pocket Duo.

[Download the signed APK](https://github.com/xXJSONDeruloXx/ZuneDroid/releases/latest)

| Zune 30 | Zune HD |
| --- | --- |
| ![Zune 30 menu](docs/classic.png) | ![Zune HD menu](docs/hd.png) |
| ![Zune 30 About](docs/version30.png) | ![Zune HD About](docs/version.png) |

## Start a player

Install the APK on Android 9 or later with 64-bit ARM support. Bring your own unmodified firmware. The APK contains no Microsoft firmware. The app recognizes these files by SHA-256, regardless of filename.

| Player | File | SHA-256 |
| --- | --- | --- |
| 30, version 3.30 (39) | KeelBaseline.cab | `0aaa0fe19d261cef741cba4fa51876a112378e056679ad227efcd35604d5bb8e` |
| 30, extracted | nk.bin | `81951eaf10feb868e2f2818aea64d15f0b2b6484458454c2655efd0668c13a11` |
| HD, version 4.5 (114) | PavoBaseline.cab | `f674a79af0db514aa934e4a630ee385f0445f9fab33bfe632da328fe55fd1702` |

The [Zune Update firmware catalog](https://www.zuneupdate.com/firmware/v4_5/zuneprod.xml) lists the [Keel package](https://www.zuneupdate.com/firmware/v4_5/KeelBaseline.cab) and the [Pavo package](https://www.zuneupdate.com/firmware/v4_5/PavoBaseline.cab). Only use firmware you have permission to run.

1. Tap Import and select the file in Android's document picker. If Downloads looks empty, browse from the internal storage entry.
2. Wait for the firmware to start. The first HD boot can take a minute or more. If the screen sleeps, press Home and swipe up from the bottom of the player.
3. Use the on-screen pad on the 30 or touch the HD directly. Players closes the current emulator and returns to the model picker. Each model keeps its own disk.

The app has no network permission. Virtual disks are sparse files in private app storage. Their logical sizes are 30 and 16 GiB. Only written blocks take space. Uninstalling removes both disks.

## Scope of the first release

This is an OS emulator with empty libraries. There is no media manager, USB sync, web access or radio stream service. The audio path is wired to Android AudioTrack. Music playback, games, physical controller mappings and long-term stability have not been validated. Only single-touch input is implemented.

On the Pocket Duo (Android 16), both original firmware images booted, accepted input, opened Settings and showed their version screens. Tests included short presses, held buttons, swiping to unlock, reopening players, Android background/foreground and an in-place APK update. A second handheld (Unisoc T618, Android 12L) rejected an invalid CAB, imported both matching files, booted to the 30 menu and unlocked to the HD menu. Allow extra time on slower devices.

## Build

Use Ubuntu 24.04 on x86-64 (WSL works). Install GCC and G++ for aarch64-linux-gnu, build-essential, pkg-config, ninja-build, libblkid-dev, Python 3 with venv, curl, git, apt and qemu-user. Use a fresh path on a Linux filesystem for the native build. Keep the checkout outside any parent Git repository.

```sh
bash native.sh "$HOME/zunedroid-build"
python3 verify.py
# Optional extraction tests
python3 verify.py /path/to/KeelBaseline.cab /path/to/PavoBaseline.cab
```

Run `./build.ps1` in PowerShell 7.4+ on Windows with a JDK on PATH, ANDROID_HOME set, SDK platform 35 and Build Tools 36.0.0. It writes `out/ZuneDroid.apk` and creates a local signing identity under LocalAppData on first use. Keep that key for your own updates. The release includes a separate native source archive with the patched QEMU tree, build inputs and library sources. The repository tag contains the Android sources and build scripts.

## Credits

Built on [Vibecoded-Emulators/Zune-HD](https://github.com/Vibecoded-Emulators/Zune-HD) and [Zune-30](https://github.com/Vibecoded-Emulators/Zune-30). Those projects implement the device models, firmware layout, settings format and disk tools. This port combines their machines in [QEMU](https://www.qemu.org/), prepares storage with [exfatprogs](https://github.com/exfatprogs/exfatprogs), extracts CABs with libmspack and connects the Android UI over private Unix sockets. See [native.sh](native.sh) for exact revisions. GPL-2.0-only for this port. Third-party components retain their licenses. Unofficial and unaffiliated with Microsoft.
