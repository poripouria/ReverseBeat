# 🎵 Reverse Beat — Party Game

> آهنگ رو برعکس بشنو · تقلید کن · حدس بزن!

---

## معماری

```
reverse_beat/
├── backend/                     # Python FastAPI (Audio AI Engine)
│   ├── main.py                  # FastAPI app + routes
│   ├── app/
│   │   ├── audio_engine.py      # VAD + clip selection + reversal
│   │   └── models.py            # Pydantic DTOs
│   └── requirements.txt
│
└── android_src/                 # Android App (Kotlin + Compose)
    ├── MainActivity.kt          # Entry + NavGraph
    ├── build.gradle.kts
    ├── AndroidManifest.xml
    ├── domain/
    │   ├── model/GameModels.kt  # Player, Team, GameSession, ClipInfo …
    │   └── usecase/UseCases.kt  # AnalyzeSong, ClipAndReverse, ReverseRecording
    ├── data/
    │   ├── remote/AudioApiService.kt   # Retrofit API interface
    │   ├── repository/AudioRepository.kt
    │   └── audio/
    │       ├── AudioManagers.kt        # ExoPlayer + AudioRecord wrappers
    │       └── LocalAudioProcessor.kt # On-device WAV reverse (offline fallback)
    ├── ui/
    │   ├── GameViewModel.kt     # Central state (StateFlow + MVVM)
    │   ├── screens/Screens.kt   # All Compose screens
    │   └── theme/RbTheme.kt     # Colors, components, design tokens
    └── di/AppModule.kt          # Hilt DI wiring
```

---

## راه‌اندازی Python Backend

### پیش‌نیازها
- Python 3.10+
- ffmpeg (برای decode فایل‌های MP3/AAC)

```bash
# Ubuntu/Debian
sudo apt install ffmpeg

# macOS
brew install ffmpeg
```

### نصب و اجرا

```bash
cd backend
pip install -r requirements.txt
python main.py
# سرور روی http://127.0.0.1:8765 بالا می‌آید
```

### تست API

```bash
# Health check
curl http://localhost:8765/health

# آنالیز یک آهنگ
curl -X POST http://localhost:8765/analyze \
  -F "file=@/path/to/song.mp3"

# خروجی مثال:
# {
#   "job_id": "a1b2c3d4",
#   "song_duration": 234.5,
#   "best_clip": {
#     "start_sec": 45.2,
#     "end_sec": 51.2,
#     "confidence": 0.87,
#     "vocal_energy": 0.0421
#   }
# }
```

---

## راه‌اندازی Android

### اتصال به Backend

```kotlin
// di/AppModule.kt — تغییر آدرس سرور
.baseUrl("http://127.0.0.1:8765/")  // همان دستگاه (adb reverse)
// یا:
.baseUrl("http://192.168.1.X:8765/") // LAN (همان شبکه WiFi)
```

### اتصال local با adb reverse

اگر بکند روی کامپیوتر اجرا می‌شود و گوشی با USB وصل است:

```bash
adb reverse tcp:8765 tcp:8765
```

### Build

```bash
# Debug APK
./gradlew assembleDebug

# Install روی دستگاه
./gradlew installDebug
```

---

## آفلاین بدون Backend

اگر سرور Python در دسترس نباشد، اپلیکیشن به صورت خودکار به **LocalAudioProcessor** سوئیچ می‌کند که:
- کلیپ را با MediaCodec decode می‌کند
- PCM را در حافظه Reverse می‌کند
- WAV خروجی می‌دهد

محدودیت: بدون VAD هوشمند، داور باید خودش زمان شروع را انتخاب کند.

---

## روند بازی

```
۱. ثبت بازیکنان (حداقل ۴، تعداد زوج)
   → انتخاب داور
   → تقسیم به تیم‌های ۲ نفره

۲. داور آهنگ انتخاب می‌کند
   → Backend: VAD → بهترین ۶ثانیه → Reverse → فایل WAV

۳. بازیکن ۱ صدا را می‌شنود
   → تقلید می‌کند
   → صدا ضبط می‌شود

۴. صدای ضبط‌شده دوباره Reverse می‌شود

۵. بازیکن ۲ نتیجه را می‌شنود
   → نام آهنگ + خواننده را حدس می‌زند

۶. داور امتیاز می‌دهد
   → نوبت تیم بعدی

۷. پایان: Leaderboard + جشن 🎉
```

---

## تنظیمات پیشرفته VAD

در `backend/app/audio_engine.py`:

```python
CLIP_DURATION = 6.0        # طول کلیپ (ثانیه)
MIN_SKIP_INTRO = 15.0      # رد کردن ابتدای آهنگ
VOCAL_ENERGY_RATIO = 0.35  # حداقل نسبت انرژی وکال
```

---

## Permissions Android

| Permission | دلیل |
|------------|------|
| RECORD_AUDIO | ضبط صدای بازیکن |
| READ_MEDIA_AUDIO | انتخاب فایل موسیقی |
| INTERNET | ارتباط با Python backend |
| WAKE_LOCK | جلوگیری از خاموش شدن صفحه |

---

## فناوری‌ها

| لایه | فناوری |
|------|--------|
| Android UI | Jetpack Compose + Material3 |
| State | ViewModel + StateFlow |
| DI | Hilt |
| Network | Retrofit + OkHttp |
| Playback | ExoPlayer (Media3) |
| Recording | AudioRecord |
| Audio AI | librosa + numpy + FastAPI |
| Format | MP3 · WAV · AAC · M4A |
