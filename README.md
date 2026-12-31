# Kernel Manager

Android app for Suzumi GKI on the POCO X7 Pro (rodin). It shows kernel and device information, detects the active root manager and SUSFS version, and includes a toggle for the kernel's charging bypass.

Package: `com.sissiogamer1.kernelmanager`

## Features

- Kernel version, build date, and Suzumi kernel compatibility
- Active root manager and SUSFS version
- Device model, Android API level, and custom ROM
- Dark theme, absolute black mode, and System Monet wallpaper colors
- Charging bypass toggle for Suzumi GKI kernels
- Quick Settings tile for charging bypass

Kernel-specific features require a Suzumi GKI kernel and root access. On other kernels the app shows an unsupported kernel warning and hides the kernel controls.

## Install

Download the latest APK from the Releases page:

https://github.com/Sissiogamer1/KernelManager/releases

Or install a build artifact from a GitHub Actions run with:

```sh
adb install KernelManager-arm64-v8a-release.apk
```

The APK is built for `arm64-v8a` and requires Android 8.0 (API 26) or newer. If an older debug-signed build is installed, uninstall it once before installing a release-signed APK.

## Charging bypass

The app only writes `1` or `0` to:

```text
/sys/class/power_supply/battery/bypass_charging
```

The kernel handles pause timing and MIVR adjustment. Root access is required to toggle it. The same toggle is also available from the Quick Settings tile after adding it from the Quick Settings edit screen.

## Build

Requires JDK 17 or newer, Android SDK Platform 37.2, and build-tools 36.0.0.

```sh
./gradlew assembleDebug
./gradlew :app:assembleRelease
```

Release builds use R8 optimization and resource shrinking, include only `arm64-v8a` native libraries, and keep only English resources.

## GitHub Actions

`.github/workflows/build-apk.yml` builds the release APK on pushes to `main`, pull requests, and manual runs. It uploads the raw APK as the `KernelManager-arm64-v8a-release.apk` artifact without zipping it.

To sign with a release key, add these repository secrets:

- `KEYSTORE_BASE64`: base64-encoded keystore file
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

Without them, the release APK is signed with the default debug key.
