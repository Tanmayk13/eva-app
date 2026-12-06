import json
import os
import re
import urllib.request
import wave
from datetime import datetime
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

from flask import Flask, jsonify, request, send_from_directory
from flask_cors import CORS
from werkzeug.utils import secure_filename

app = Flask(__name__)
CORS(app)

BASE_DIR = Path(__file__).resolve().parent
ENV_FILE = BASE_DIR / ".env"
UPLOAD_DIR = BASE_DIR / "uploads"
PENDANT_RECORDINGS_DIR = BASE_DIR / "pendant_recordings"
UPLOAD_DIR.mkdir(parents=True, exist_ok=True)
PENDANT_RECORDINGS_DIR.mkdir(parents=True, exist_ok=True)

ALLOWED_AUDIO_EXTENSIONS = {".wav", ".mp3", ".m4a", ".aac", ".ogg", ".flac", ".webm"}
CLOUD_UPLOAD_LIMIT_BYTES = 24 * 1024 * 1024  # 24 MB safe limit for OpenAI/Groq audio endpoints


def _parse_dotenv() -> Dict[str, str]:
    values: Dict[str, str] = {}
    if not ENV_FILE.exists():
        return values
    try:
        for raw_line in ENV_FILE.read_text(encoding="utf-8").splitlines():
            line = raw_line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            key, val = line.split("=", 1)
            key = key.strip()
            val = val.strip().strip('"').strip("'")
            if key and val:
                values[key] = val
    except Exception as exc:
        app.logger.warning("Failed reading %s: %s", ENV_FILE, exc)
    return values


def get_config(name: str, default: str = "") -> str:
    env_val = os.getenv(name, "").strip()
    if env_val:
        return env_val
    dotenv_val = _parse_dotenv().get(name, "").strip()
    return dotenv_val or default


def detect_transcription_engine() -> str:
    if get_config("GROQ_API_KEY"):
        return "groq-whisper-api"
    return "groq-whisper-api-not-configured"


def detect_llm_engine() -> str:
    if get_config("GEMINI_API_KEY"):
        return "gemini"
    return "gemini-not-configured"


def inspect_wav_metadata(file_path: Path) -> Tuple[Optional[float], Optional[int], Optional[int]]:
    if file_path.suffix.lower() != ".wav":
        return None, None, None
    try:
        with wave.open(str(file_path), "rb") as wf:
            frames = wf.getnframes()
            rate = wf.getframerate()
            channels = wf.getnchannels()
            duration = frames / float(rate) if rate > 0 else None
            return duration, rate, channels
    except Exception:
        return None, None, None


def _transcribe_with_openai_compatible(
    file_path: Path,
    api_key: str,
    models: List[str],
    lang_code: Optional[str],
    base_url: Optional[str] = None,
) -> Optional[str]:
    if file_path.stat().st_size > CLOUD_UPLOAD_LIMIT_BYTES:
        app.logger.warning("Audio file %s exceeds 24 MB cloud upload limit; skipping single-file API.", file_path.name)
        return None
    from openai import OpenAI

    client = OpenAI(api_key=api_key, base_url=base_url) if base_url else OpenAI(api_key=api_key)
    last_err: Optional[Exception] = None
    for model_name in models:
        try:
            with open(file_path, "rb") as audio_fp:
                kwargs: Dict[str, Any] = {
                    "model": model_name,
                    "file": audio_fp,
                }
                if lang_code:
                    kwargs["language"] = lang_code
                result = client.audio.transcriptions.create(**kwargs)
            text = (getattr(result, "text", None) or "").strip()
            if text:
                return text
        except Exception as exc:
            last_err = exc
            app.logger.warning("Transcription model %s failed: %s", model_name, exc)
    if last_err:
        raise last_err
    return None


def transcribe_audio(file_path: Path, language: str, diarize: bool) -> Tuple[str, str]:
    lang_code = None if not language or language.lower() == "auto-detect" else language[:2].lower()

    groq_key = get_config("GROQ_API_KEY")
    if not groq_key:
        raise RuntimeError("GROQ_API_KEY is not configured")

    try:
        groq_model = get_config("GROQ_WHISPER_MODEL", "whisper-large-v3-turbo")
        text = _transcribe_with_openai_compatible(
            file_path,
            groq_key,
            [groq_model],
            lang_code,
            base_url="https://api.groq.com/openai/v1",
        )
        if text:
            return format_diarization(text, diarize), "groq-whisper-api"
        raise RuntimeError("Groq Whisper returned an empty transcript")
    except Exception as exc:
        app.logger.error("Groq Whisper transcription failed: %s", exc)
        raise RuntimeError(f"Groq Whisper transcription failed: {exc}") from exc


def format_diarization(transcript: str, diarize: bool) -> str:
    if not diarize:
        return transcript
    lines = [line.strip() for line in transcript.splitlines() if line.strip()]
    if any(re.match(r"^(Speaker\s*\d+|[A-Z][a-z]+):", line) for line in lines):
        return "\n".join(lines)
    if len(lines) == 1:
        sentences = [s.strip() for s in re.split(r"(?<=[.!?])\s+", lines[0]) if s.strip()]
        lines = sentences or lines
    labeled = []
    for idx, line in enumerate(lines):
        speaker = f"Speaker {(idx % 2) + 1}"
        labeled.append(f"{speaker}: {line}")
    return "\n".join(labeled)


def _prepare_transcript_for_llm(transcript: str, max_chars: int = 45000) -> str:
    if len(transcript) <= max_chars:
        return transcript
    head = int(max_chars * 0.45)
    mid_len = int(max_chars * 0.25)
    tail = max_chars - head - mid_len
    mid_start = max(head, (len(transcript) - mid_len) // 2)
    return (
        transcript[:head]
        + "\n\n[...middle section excerpt...]\n\n"
        + transcript[mid_start:mid_start + mid_len]
        + "\n\n[...closing section...]\n\n"
        + transcript[-tail:]
    )


def _build_mom_prompt(transcript: str, mode: str) -> str:
    prepared = _prepare_transcript_for_llm(transcript)
    return (
        "You are an expert executive assistant producing concise Minutes of Meeting (MoM).\n"
        "Use only the supplied transcript as the source of truth. Do not invent people, facts, decisions, deadlines, or actions.\n"
        "Treat a speaker's stated intention or commitment as an action item, including phrases such as "
        "'I want to...', 'I plan to...', 'I need to...', 'I will...', 'we will...', and 'let's...'. "
        "Copy each action item verbatim from the transcript so it can be verified; do not infer, paraphrase, "
        "or create generic tasks. If no task or intention is explicitly stated, return an empty list.\n"
        "Keep every field concise. Use plain-language strings for all list items; never put JSON objects or JSON-formatted text inside a list.\n"
        "If the transcript does not explicitly support a value, use an empty string or empty list rather than guessing.\n"
        "Analyze the full transcript and return STRICT valid JSON with these exact keys:\n"
        "- \"title\": A concise, descriptive meeting title reflecting the actual topic (do NOT use filenames).\n"
        "- \"summary\": A brief summary of 1 to 3 sentences covering only the main points and outcomes.\n"
        "- \"key_discussion_points\": A list of up to 5 short points covering the main topics discussed.\n"
        "- \"decisions_made\": A concise list only of choices or agreements explicitly settled in the conversation; intentions and proposals are not decisions. Use an empty list if none were settled.\n"
        "- \"action_items\": A concise list of explicitly mentioned tasks, plans, intentions, or follow-ups, including first-person intentions such as 'I want to...' or 'I will...'. Keep each item verbatim, with owner or deadline only when stated. Use an empty list if none were mentioned.\n\n"
        f"Recording profile: {mode}\n\n"
        f"Transcript:\n{prepared}"
    )


def _extract_json_object(raw_text: str) -> Dict[str, Any]:
    cleaned = raw_text.strip()
    if cleaned.startswith("```"):
        cleaned = re.sub(r"^```(?:json)?\s*", "", cleaned)
        cleaned = re.sub(r"\s*```$", "", cleaned)
    start = cleaned.find("{")
    end = cleaned.rfind("}")
    if start != -1 and end > start:
        cleaned = cleaned[start:end + 1]
    return json.loads(cleaned)


def generate_mom_with_llm(transcript: str, mode: str) -> Optional[Dict[str, Any]]:
    prompt = _build_mom_prompt(transcript, mode)
    system_msg = (
        "You are a meticulous meeting analyst. Output strict valid JSON with concise Minutes of Meeting. "
        "Use only the supplied audio transcript as the source of truth. Include a speaker's explicit "
        "intentions such as 'I want to...' or 'I will...' as verbatim action items. Do not treat proposals "
        "or intentions as decisions; decisions require an explicitly settled choice or agreement."
    )

    gemini_key = get_config("GEMINI_API_KEY")
    if not gemini_key:
        raise RuntimeError("GEMINI_API_KEY is not configured")

    try:
        model_name = get_config("GEMINI_MODEL", "gemini-2.5-flash")
        payload = {
            "systemInstruction": {"parts": [{"text": system_msg}]},
            "contents": [{"parts": [{"text": prompt}]}],
            "generationConfig": {
                "responseMimeType": "application/json",
                "temperature": 0.3,
            },
        }
        req = urllib.request.Request(
            f"https://generativelanguage.googleapis.com/v1beta/models/{model_name}:generateContent",
            data=json.dumps(payload).encode("utf-8"),
            headers={
                "Content-Type": "application/json",
                "x-goog-api-key": gemini_key,
            },
        )
        with urllib.request.urlopen(req, timeout=90) as response:
            data = json.loads(response.read().decode("utf-8"))
        parts = (((data.get("candidates") or [{}])[0].get("content") or {}).get("parts") or [])
        content = "\n".join(part.get("text", "") for part in parts if part.get("text"))
        if not content:
            raise RuntimeError("Gemini returned an empty summary")
        return _extract_json_object(content)
    except Exception as exc:
        app.logger.error("Gemini summary generation failed: %s", exc)
        raise RuntimeError(f"Gemini summary generation failed: {exc}") from exc


def normalize_mom_payload(raw: Dict[str, Any], transcript: str) -> Dict[str, Any]:
    def as_str_list(val: Any) -> List[str]:
        if not isinstance(val, list):
            return []

        cleaned: List[str] = []
        text_keys = ("action_item", "actionItem", "action", "task", "description", "text", "item", "title")
        for item in val:
            if isinstance(item, dict):
                text = next(
                    (item.get(key).strip() for key in text_keys
                     if isinstance(item.get(key), str) and item.get(key).strip()),
                    "",
                )
                if text:
                    details = []
                    owner = item.get("owner")
                    deadline = item.get("deadline") or item.get("due_date")
                    if isinstance(owner, str) and owner.strip():
                        details.append(f"Owner: {owner.strip()}")
                    if isinstance(deadline, str) and deadline.strip():
                        details.append(f"Due: {deadline.strip()}")
                    if details:
                        text = f"{text} ({'; '.join(details)})"
                item_text = text
            elif isinstance(item, str):
                item_text = item.strip()
                if item_text.startswith("{") or item_text.startswith("["):
                    try:
                        parsed = json.loads(item_text)
                    except json.JSONDecodeError:
                        item_text = ""
                        parsed = None
                    if isinstance(parsed, dict):
                        item_text = next(
                            (parsed.get(key).strip() for key in text_keys
                             if isinstance(parsed.get(key), str) and parsed.get(key).strip()),
                            "",
                        )
                    elif isinstance(parsed, list):
                        cleaned.extend(as_str_list(parsed))
                        continue
            else:
                item_text = ""
            if item_text:
                cleaned.append(item_text)
        return cleaned

    action_items = as_str_list(raw.get("action_items"))
    transcript_text = re.sub(r"[^a-z0-9]+", " ", transcript.lower()).strip()
    grounded_actions = []
    placeholder = "review this recording and follow up with the team by tomorrow"
    seen_actions = set()
    for action in action_items:
        normalized_action = re.sub(r"[^a-z0-9]+", " ", action.lower()).strip()
        if placeholder in normalized_action:
            continue
        if normalized_action and normalized_action in transcript_text and normalized_action not in seen_actions:
            grounded_actions.append(action)
            seen_actions.add(normalized_action)

    explicit_intent = re.compile(
        r"\b(?:I\s+(?:want|plan|intend|need|will)\s+to|"
        r"I\s+am\s+going\s+to|I['’](?:ll|m)\s+going\s+to|"
        r"I['’]ll|we\s+(?:want|plan|intend|need|will)\s+to|"
        r"we\s+are\s+going\s+to|we['’]ll|let['’]s)\b",
        re.IGNORECASE,
    )
    for line in transcript.splitlines():
        for sentence in re.split(r"(?<=[.!?])\s+", line.strip()):
            sentence = re.sub(
                r"^(?:Speaker\s*\d+|[A-Za-z][A-Za-z0-9 _-]{0,30}):\s*",
                "",
                sentence,
            ).strip()
            normalized_sentence = re.sub(r"[^a-z0-9]+", " ", sentence.lower()).strip()
            if (
                explicit_intent.search(sentence)
                and normalized_sentence
                and normalized_sentence not in seen_actions
                and placeholder not in normalized_sentence
            ):
                grounded_actions.append(sentence)
                seen_actions.add(normalized_sentence)

    return {
        "title": str(raw.get("title") or "").strip(),
        "transcript": transcript,
        "summary": str(raw.get("summary") or "").strip(),
        "key_discussion_points": as_str_list(raw.get("key_discussion_points")),
        "decisions_made": as_str_list(raw.get("decisions_made")),
        "action_items": grounded_actions,
    }


@app.get("/")
@app.get("/api/health")
@app.get("/health")
def health() -> Any:
    return jsonify({
        "status": "ok",
        "service": "Eva MoM Backend",
        "transcription_engine": detect_transcription_engine(),
        "llm_engine": detect_llm_engine(),
    })


@app.post("/api/process-audio")
def process_audio() -> Any:
    if "audio" not in request.files:
        return jsonify({"error": "Missing 'audio' multipart file"}), 400

    audio_file = request.files["audio"]
    if not audio_file or not audio_file.filename:
        return jsonify({"error": "Empty audio filename"}), 400

    filename = secure_filename(audio_file.filename) or f"audio_{int(datetime.now().timestamp())}.wav"
    ext = Path(filename).suffix.lower() or ".wav"
    if ext not in ALLOWED_AUDIO_EXTENSIONS:
        filename = f"{Path(filename).stem}.wav"

    mode = request.form.get("mode", "FORMAL_MEETING")
    language = request.form.get("language", "Auto-Detect")
    diarize = request.form.get("diarize", "true").lower() == "true"

    saved_path = UPLOAD_DIR / f"{int(datetime.now().timestamp())}_{filename}"
    audio_file.save(saved_path)

    try:
        transcript, engine = transcribe_audio(saved_path, language, diarize)
        llm_raw = generate_mom_with_llm(transcript, mode)
        mom = normalize_mom_payload(llm_raw or {}, transcript)
        app.logger.info("Processed %s via %s (llm=%s)", saved_path.name, engine, detect_llm_engine())
        return jsonify(mom), 200
    except Exception as exc:
        app.logger.exception("Failed to process audio %s", saved_path.name)
        return jsonify({"error": str(exc)}), 500


# Optional local Wi-Fi pendant simulation endpoints for testing Wi-Fi sync from a PC
@app.get("/recordings")
def list_pendant_recordings() -> Any:
    items = []
    for path in sorted(PENDANT_RECORDINGS_DIR.iterdir()):
        if path.is_file() and path.suffix.lower() in ALLOWED_AUDIO_EXTENSIONS:
            duration, _, _ = inspect_wav_metadata(path)
            items.append({
                "filename": path.name,
                "sizeBytes": path.stat().st_size,
                "durationSeconds": int(round(duration)) if duration else 60,
            })
    return jsonify(items), 200


@app.get("/recordings/<path:filename>")
def download_pendant_recording(filename: str) -> Any:
    return send_from_directory(PENDANT_RECORDINGS_DIR, filename, as_attachment=True)


@app.delete("/recordings/<path:filename>")
def delete_pendant_recording(filename: str) -> Any:
    target = (PENDANT_RECORDINGS_DIR / secure_filename(filename)).resolve()
    if target.parent == PENDANT_RECORDINGS_DIR.resolve() and target.exists():
        target.unlink()
        return jsonify({"deleted": filename}), 200
    return jsonify({"error": "Not found"}), 404


if __name__ == "__main__":
    port = int(get_config("PORT", "5000"))
    app.run(host="0.0.0.0", port=port, debug=True)
