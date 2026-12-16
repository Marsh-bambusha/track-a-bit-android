# Track a Bit

> Energy estimates are approximate and are not medical advice.

**[Download Track a Bit for Android (APK)](https://github.com/Marsh-bambusha/track-a-bit-android/releases/latest/download/Track-a-Bit.apk)** · [Release notes and checksum](https://github.com/Marsh-bambusha/track-a-bit-android/releases/latest)

On Android 8.0 or newer, open this page on your phone, tap the download link, open **Track-a-Bit.apk** and choose **Install**. No GitHub account or development tools are required.

If you previously installed a debug build, read the release notes before uninstalling it. Removing the app erases its diary.

An offline-first Android app for tracking meals, daily calorie targets, hydration, workouts and weight trends. Built with Kotlin, Jetpack Compose, Material 3 and Room.

## Features

- **Day (dashboard)** — See calories remaining, calories burned, macro progress, water intake and meal streaks.
- **Goal planner** — Set a target weight and date, review an estimate or choose a personal limit for today or every day.
- **Food diary** — Search products, scan a barcode, type its digits or create reusable foods. Camera provides a temporary meal photo for manual entry.
- **Move** — Log workouts and steps, read or send selected data with Health Connect, and chart weigh-ins in the **Weight** tab.
- **Extras** — Add a home-screen widget, enable weekly summaries or export diary entries to CSV.

## Build from source

Open the project in Android Studio. Install Android SDK Platform 37, Build Tools 36.0.0 and Platform Tools using SDK Manager. Select JDK 21 for Gradle and sync the project. Start an emulator or connect an Android 8.0 or newer device, then choose **Run**.

The included Gradle wrapper also supports command-line builds from the project root.

| Task | macOS and Linux | Windows PowerShell |
|---|---|---|
| Build debug APK | `./gradlew assembleDebug` | `.\gradlew.bat assembleDebug` |
| Install on a device | `./gradlew installDebug` | `.\gradlew.bat installDebug` |
| Unit tests and coverage | `./gradlew test coverage` | `.\gradlew.bat test coverage` |
| Android tests | `./gradlew connectedAndroidTest` | `.\gradlew.bat connectedAndroidTest` |
| Android lint | `./gradlew lint` | `.\gradlew.bat lint` |

The debug APK is generated in `app/build/outputs/apk/debug/`. Android tests require a running device or emulator.

## Privacy and integrations

The diary stays on the device. Product lookup sends the product name or barcode to [Open Food Facts](https://world.openfoodfacts.org/) (ODbL). No API key is required. Barcode scanning uses Google Play services. Camera previews stay in memory and do not estimate nutrition.

On Day, tap **Connect** beside calories burned to grant read-only access to active calories. On Move, **Connect health data** requires read and write access for steps, workouts and weight before enabling Health Connect actions.

- **Reads** — Day shows active calories burned for the selected date when a compatible fitness app has written that data to Health Connect. Day refreshes while visible and offers a manual sync. Without a reading it shows a workout estimate. The food allowance stays unchanged. On Move, **Read selected day** shows total steps, workout sessions and weight readings for the selected date.
- **Writes** — On Move, tap **Send** on a selected diary entry to write a step count, workout session or weight reading to Health Connect.

Other authorized apps may read submitted records.

CSV exports are unencrypted and should be handled as private data. Energy estimates are approximate and are not medical advice.

## Architecture

```mermaid
flowchart LR
  UI[Compose] -->|events| VM[DiaryModel]
  VM --> R[Repository]
  R --> DB[(Room)]
  R -->|optional search| OFF[Open Food Facts]
  DB -->|Flow via repository| VM
  VM -->|daily state| UI
  VM --> E[Energy calculations]
```

## Documentation

[Code guide](CODE_GUIDE.md) · [Architecture](ARCHITECTURE.md) · [Design decisions](DECISIONS.md) · [Feature research](FEATURES.md) · [Changelog](CHANGELOG.md)
