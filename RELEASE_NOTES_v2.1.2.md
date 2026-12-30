# Reverse Beat v2.1.2

## Fix

- Disabled release-code minification after the minified APK crashed during startup in the
  Compose UI runtime.

## Technical Notes

- Android `versionCode` is 23 and `versionName` is 2.1.2.
- Local, approximate song ranking and manual clip selection from v2.1.1 are unchanged.
- The sideload APK uses the local Android debug signing key for testing only.

## Validation

- Release APK installed and launched on the Android 36 emulator without a startup crash.
