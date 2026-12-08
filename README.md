# DriveDeck Android Launcher

A native Kotlin Android HOME launcher starter project for Android 13 head units.

## Features in this build
- Landscape-first home dashboard with live clock/date
- Home / default launcher intent filters
- Large touch-friendly tiles
- Maps, music, phone dialer, Android settings and weather search shortcuts
- Installed-app browser using Android package visibility query declarations
- No third-party libraries and no dangerous permissions

## Build the APK
1. Open this folder in Android Studio (Giraffe or newer).
2. Allow Gradle sync and install Android SDK Platform 35 if prompted.
3. Select **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
4. Install `app/build/outputs/apk/debug/app-debug.apk` on the head unit.
5. Press Home and choose **DriveDeck**, then select **Always** if you want it as the default launcher.

## Notes
- This is a starter release. Maps/music shortcuts launch supported apps only if installed.
- Weather opens a web search; live weather API integration is not included yet.
- Vehicle telemetry, steering-wheel CAN controls, Bluetooth device management and automatic day/night integration depend on the head unit hardware/firmware and are not assumed.
- To change the package ID, update `namespace` and `applicationId` in `app/build.gradle` and the Kotlin package path.
