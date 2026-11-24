# Workout

Personal Android tracker for Jeremy Ethier's full-body A/B/C routine
(https://www.youtube.com/watch?v=B12MXF0bSFo). Kotlin + Jetpack Compose + Room, no backend.

## Build

Toolchain is user-local (no Android Studio):

```sh
export JAVA_HOME=~/opt/jdk-17.0.21.1+2 ANDROID_HOME=~/Android/Sdk
./gradlew testDebugUnitTest assembleRelease
# APK: app/build/outputs/apk/release/app-release.apk
```

Release is signed with `~/.android/debug.keystore`. Keep that file: an APK signed with a different key
cannot update the installed app, and uninstalling wipes its data (export a backup first).

## Data

- Room DB `workout.db`; schema history in `app/schemas/` - bump the version and add a migration on any entity change.
- Home → Backup → Export writes a JSON file; Import replaces all data with it.
