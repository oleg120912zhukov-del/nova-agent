# Nova Agent

A minimal Android application built with Kotlin, Jetpack Compose and Material 3.

## Requirements

- Android Studio Ladybug or newer
- JDK 17
- Gradle 8.11.1
- Android SDK 35

## Build

Open the project in Android Studio and run the `app` configuration, or run:

```bash
gradle --no-daemon assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Configuration

- Application ID: `app.nova.agent`
- Minimum SDK: 29
- Target SDK: 35
- UI: Jetpack Compose + Material 3
- Dependency injection: Koin

Every push triggers the GitHub Actions Android build. The debug APK is uploaded as the `nova-agent-debug-apk` workflow artifact.
