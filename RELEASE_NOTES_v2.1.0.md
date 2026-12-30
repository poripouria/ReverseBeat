# Reverse Beat v2.1.0

## Highlights

- Improved MP3 clip extraction by decoding a bounded 250 ms context around the requested
  segment, then retaining strict timestamp-based sample mapping and exact clip boundaries.
- Added timeline tests for preroll/postroll ranges and emulator-backed MP3 extraction through
  the game clip use case.
- Unified the Android app and backend version to 2.1.0.

## Technical Notes

- Android `versionCode` is 21 and `versionName` is 2.1.0.
- Automated song analysis still uses the backend. Manual clip selection and local extraction
  remain available when the backend is unreachable.
- The local debug APK is signed with the debug key and is for testing only. A production APK
  requires a separately configured release signing key.

## Validation

- Unit tests and connected Android instrumentation tests pass on the Pixel 3a API 36 emulator.
- MP3 instrumentation uses a generated synthetic fixture; it does not replace validation of
  the original user MP3 on a physical device.
