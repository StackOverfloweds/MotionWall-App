# MotionWall

A modern Android live wallpaper application built with **Kotlin** and **Jetpack Compose**.

MotionWall lets users import their own MP4 videos, preview them, and use them as live wallpapers on Android devices.

> **Project status:** Version 1.0.0. The app can import, list, select, delete, and preview MP4 videos, and play one as the live wallpaper.

## Download

1. Download the APK from the [latest release](https://github.com/StackOverfloweds/MotionWall-App/releases/latest) on a device with Android 8.0 or newer.
2. Open the file and allow installation from this source when Android asks.
3. Open MotionWall, import an MP4 video, and tap **Set as Wallpaper**.

## Project goals

- Import MP4 videos from device storage.
- Keep imported videos available inside the app.
- Preview selected videos before applying them.
- Play videos in a seamless loop.
- Set a selected video as the Android live wallpaper.
- Provide in-app controls and settings for wallpaper behavior.

## Current implementation

The current project contains:

- Android application module.
- Kotlin launcher activity.
- Jetpack Compose UI foundation.
- Material 3 dependency.
- MP4 import into private app storage.
- Video library with thumbnails, selection, and deletion.
- Looping, muted video preview using AndroidX Media3.
- Live wallpaper service that plays the applied video and pauses while hidden.
- Settings for display mode, playback speed, and pausing in Battery Saver.
- Android manifest and application theme resources.
- Gradle Wrapper configuration.

## Planned development

Features will be implemented and tested one at a time.

| Feature | Status |
|---|---|
| Initial Android project setup | Done |
| Basic launcher activity | Done |
| Initial Compose screen | Done |
| Main dashboard UI | Done |
| MP4 import using Android Storage Access Framework | Done |
| Imported video management | Done |
| Video preview and playback with AndroidX Media3 | Done |
| Android `WallpaperService` integration | Done |
| Apply video as live wallpaper | Done |
| Wallpaper controls and settings | Done |
| Performance and battery optimization | In testing |

Statuses will be updated as each feature is implemented and verified.

## Technology stack

| Technology | Current use |
|---|---|
| Kotlin | Application language |
| Jetpack Compose | Declarative UI |
| Material 3 | UI components and design system |
| Android Gradle Plugin | Android build system |
| Gradle Wrapper | Reproducible Gradle execution |
| AndroidX Core KTX | Android Kotlin extensions |
| AndroidX Media3 ExoPlayer | Video preview and wallpaper playback |
| AndroidX Media3 Transformer | Screen-sized copy of the wallpaper video |
| Android `WallpaperService` | Live wallpaper |

## Project configuration

Current Android configuration:

| Setting | Value |
|---|---|
| Project name | MotionWall |
| Application ID | `io.github.stackoverfloweds.motionwall` |
| Namespace | `com.example.motionwall` |
| Version name | `1.0.0` |
| Version code | `1` |
| Minimum SDK | API 26 |
| Compile SDK | API 37 |
| Target SDK | API 37 |
| Java compatibility | Java 17 |
| Android Gradle Plugin | `9.5.3` |
| Gradle Wrapper | `9.6.0` |
| Compose BOM | `2026.09.00` |
| Compose Compiler plugin | `2.2.10` |

## Requirements

To build the project locally, install:

- JDK 17 or a compatible JDK supported by the configured Android Gradle Plugin and Gradle versions.
- Android SDK with API 37 platform and required build tools.
- Android platform tools (`adb`) if installing from the command line.
- Git.

The project can be developed using Android Studio or another editor such as Visual Studio Code, provided the Android SDK and command-line build tools are configured.

## Getting started

### 1. Clone the repository

```bash
git clone https://github.com/StackOverfloweds/MotionWall-App.git
cd MotionWall-App
```

### 2. Configure the Android SDK

Make sure the Android SDK is installed and that Gradle can locate it.

If necessary, create or update `local.properties` in the project root with your local SDK path. This file is machine-specific and should not be committed.

Example for Linux:

```properties
sdk.dir=/home/<your-user>/Android/Sdk
```

Use the actual SDK location on your machine.

### 3. Make the Gradle Wrapper executable (Linux/macOS)

```bash
chmod +x gradlew
```

### 4. Build the debug APK

Linux/macOS:

```bash
./gradlew clean assembleDebug
```

Windows:

```bat
gradlew.bat clean assembleDebug
```

The debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

### 5. Install on a connected Android device

Enable USB debugging on the Android device, connect it to the computer, and verify the connection:

```bash
adb devices
```

Install the APK:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### 6. Build a signed release APK (maintainers)

Create `keystore.properties` in the project root. Git ignores this file, and the signing key should be kept outside the repository:

```properties
storeFile=/path/to/motionwall-release.jks
storePassword=...
keyAlias=motionwall
keyPassword=...
```

```bash
./gradlew assembleRelease
```

The signed APK is generated at `app/build/outputs/apk/release/app-release.apk`. Without `keystore.properties` the APK is unsigned and cannot be installed.

## Development workflow

MotionWall is developed incrementally, one feature at a time.

For each feature:

1. Define the feature scope and expected behavior.
2. Implement the required code while preserving working functionality.
3. Build the application.
4. Test the feature on an Android device.
5. Fix issues and verify the result.
6. Update this README and the project progress documentation when appropriate.

Do not mark a feature as complete until its implementation has been tested.

## Android background behavior

The live wallpaper uses Android's `WallpaperService` lifecycle rather than relying on the app remaining open.

Closing the MotionWall app or removing it from the Recent Apps screen is not the same as force-stopping it. Android controls the wallpaper service lifecycle, and users can change the wallpaper or force-stop the app through system settings.

## Repository hygiene

The repository should contain source code and required project configuration, but not machine-specific or generated files.

Examples of files that should not be committed:

- `local.properties`
- `.gradle/`
- `build/`
- `app/build/`
- APK and AAB build outputs
- IDE-local workspace files
- Signing keys and secret configuration

See `.gitignore` for the complete ignore rules.

## Contributing and issue reports

This project is currently under active development. Feature work is being handled incrementally.

When reporting an issue, include:

- Android device model.
- Android version.
- Steps to reproduce the issue.
- Expected behavior.
- Actual behavior.
- Relevant build or runtime logs, if available.

## License

No license has been specified yet. Unless a license is added to this repository, all rights are reserved by the copyright holder. Do not assume the project is open source or available for redistribution.
