# Kernel Manager

Android app for Suzumi GKI. It shows device and kernel information, detects the root manager and SUSFS version, includes theme and absolute black switches, and provides a kernel-managed charging bypass toggle.

Package: `com.sissiogamer1.kernelmanager`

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
