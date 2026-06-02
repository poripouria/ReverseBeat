# Reverse Beat

Reverse Beat is a party game where players hear a reversed music clip, imitate it, and the second player guesses the original song.

## Release Status

- Current release: 1.1.0
- Android app versionName: 1.1.0
- Android app versionCode: 11
- Backend API version: 1.1.0

## Project Structure

```text
reverse_beat_project/
├─ android_src/          Android app (Kotlin + Compose)
├─ backend/              FastAPI audio processing service
├─ gradle/               Gradle wrapper and version catalog
└─ README.md
```

## Main Features

- Team-based party flow for 4+ players
- Smart clip analysis in backend
- Reverse clip generation for gameplay
- Record and reverse player voice for guessing phase
- Offline fallback audio processing in Android app

## Local Setup

### 1) Backend

Requirements:

- Python 3.10+
- FFmpeg

Run:

```bash
cd backend
pip install -r requirements.txt
python main.py
```

Health check:

```bash
curl http://127.0.0.1:8765/health
```

### 2) Android app

Build debug APK:

```bash
./gradlew :android_src:assembleDebug
```

Install debug APK on connected phone:

```bash
./gradlew :android_src:installDebug
```

If backend runs on your PC and phone is connected by USB:

```bash
adb reverse tcp:8765 tcp:8765
```

## Secure Install For Other Users

To let others install without security risk:

1. Publish only Release builds, not Debug builds.
2. Sign APK with your own release keystore.
3. Upload only the signed APK to GitHub Releases.
4. Publish SHA-256 checksum beside APK.
5. Ask users to install only from your GitHub Releases page.

Generate SHA-256 on Windows:

```powershell
CertUtil -hashfile .\app-release.apk SHA256
```

Users should verify the checksum before install.

## First GitHub Release (v1.1.0)

Recommended steps:

1. Create GitHub repository.
2. Push source code with `.gitignore` active.
3. Create tag `v1.1.0`.
4. Build signed release APK.
5. Open GitHub Releases and create release from `v1.1.0` tag.
6. Attach:
   - `app-release.apk`
   - SHA-256 checksum text
7. Add release notes with gameplay and install instructions.

Example git commands:

```bash
git init
git add .
git commit -m "chore: prepare v1.1.0 release"
git branch -M main
git remote add origin https://github.com/<your-username>/<your-repo>.git
git push -u origin main
git tag v1.1.0
git push origin v1.1.0
```

## Notes

- Never commit `.venv`, `build`, `.gradle`, local IDE settings, or signing files.
- Never commit private keystores (`.jks`, `.keystore`) into repository.
- Keep backend CORS policy strict before production deployment.
