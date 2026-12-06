# Eva — Native Android App (Kotlin + Jetpack Compose + MVVM + Room)

## Install on Your Android Phone (Android 10 – 15)

### Option 1: Install Directly via Android Studio (Recommended)
1. Open **Android Studio** (Ladybug or newer) and choose **Open** → select this extracted folder.
2. Wait for Gradle Sync to finish downloading dependencies (Android SDK 35 + JDK 17).
3. Connect your Android phone via USB with **USB Debugging** enabled and click **Run (▶)**.
4. Or generate a shareable APK via **Build → Build Bundle(s) / APK(s) → Build APK(s)** (`app/build/outputs/apk/debug/app-debug.apk`) and install it on any Android 10+ device.

### Option 2: Build APK from Command Line
If you have Gradle 8.7+ and Android SDK 35 installed:
```bash
gradle assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Backend Server (`backend/`)

The Flask MoM processing backend lives in `backend/app.py`.

```bash
cd backend
pip install -r requirements.txt
python app.py
```

- Android Emulator URL: `http://10.0.2.2:5000`
- Physical Phone URL (same Wi-Fi): `http://<YOUR_PC_LAN_IP>:5000`
- See `backend/README.md` to configure Groq Whisper transcription and Gemini meeting-note generation.
