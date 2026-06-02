# Reverse Beat v1.1.0

## Highlights

- Unified app and backend version to 1.1.0
- Improved repository readiness for public GitHub release
- Added stronger ignore rules to prevent accidental commit of build, cache, and sensitive files
- Updated project README with secure installation and release workflow

## Technical Changes

- Android UI now shows dynamic version from BuildConfig (`VERSION_NAME`)
- Backend FastAPI service version updated to `1.1.0`
- Health endpoint now returns backend version `1.1.0`

## Installation

1. Download APK only from official GitHub Releases page.
2. Verify SHA-256 checksum before install.
3. Install the APK on Android device.

## Security

- Release artifacts must be signed with release keystore
- Keystore and signing secrets are not included in repository
