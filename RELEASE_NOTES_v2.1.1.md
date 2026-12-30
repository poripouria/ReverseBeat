# Reverse Beat v2.1.1

## Highlights

- Song selection no longer depends on a backend running at `127.0.0.1` on the phone.
- Selected tracks are ranked locally on-device; suggestions are explicitly approximate and
  require preview or manual confirmation.
- Clip preview, extraction, reversal, and recording reversal remain on-device.

## Technical Notes

- Android `versionCode` is 22 and `versionName` is 2.1.1.
- The backend `/analyze` endpoint remains available to backend clients but is not used by this
  Android app build.
- Sideload APKs signed with the local Android debug key are for testing only; production
  distribution requires a managed release signing key.

## Validation

- Android unit tests, connected instrumentation tests, and release compilation pass.
- On-device suggestions are heuristic, uncalibrated, and are not reliable vocal detection.
