# Eva MoM Flask Backend

Local Flask API server for the Eva Android app (`POST /api/process-audio` and `GET /api/health`).

## Quick Start

```bash
cd backend
python -m venv .venv
# Windows:
.venv\Scripts\activate
# macOS/Linux:
# source .venv/bin/activate

pip install -r requirements.txt
python app.py
```

The server listens on `0.0.0.0:5000`.

### Where to Add API Keys (`backend/.env`)
Open `backend/.env` and configure both providers, then restart `python app.py`:

```env
# Groq Whisper transcription
GROQ_API_KEY=gsk_...
GROQ_WHISPER_MODEL=whisper-large-v3-turbo

# Gemini summary and meeting extraction
GEMINI_API_KEY=...
GEMINI_MODEL=gemini-2.5-flash
```

Groq Whisper is the source for the transcript. Gemini receives only that transcript and produces the title, summary, key discussion points, decisions, and action items. Processing requires both keys; there is no local or extractive fallback.

### Connecting from Android
- **Android Emulator**: set Flask Server Base URL in Eva **Settings** to `http://10.0.2.2:5000`
- **Physical Phone (same Wi-Fi)**: set Flask Server Base URL to `http://<YOUR_PC_LAN_IP>:5000` and tap **Test Server Connection**.
