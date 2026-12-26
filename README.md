# PolyDub

PolyDub accepts the owner's YouTube interview recordings, transcribes and diarizes them, translates speech to English/Hindi/Marathi, synthesizes preset per-speaker voices, and serves downloadable dubbed videos through a small web UI.

```mermaid
flowchart LR
  Browser --> API[Spring Boot API]
  API --> DB[(MySQL)]
  API --> Worker[FastAPI worker]
  Worker --> Media[yt-dlp + ffmpeg]
  Worker --> ML[Whisper + pyannote]
  Worker --> Translate[Gemini]
  Worker --> TTS[edge-tts]
```

## Stack

Python 3.11, FastAPI, yt-dlp, ffmpeg, faster-whisper, pyannote.audio, Gemini free tier, edge-tts, Java 25, Spring Boot, Flyway, MySQL 8.4, Docker Compose, pytest and JUnit.

## Docker quick start

Copy `.env.example` to `.env`, set `MYSQL_PASSWORD` and `MYSQL_ROOT_PASSWORD`, then run:

```powershell
docker compose up --build -d
```

Open `http://127.0.0.1:8080`. The API and worker read: `MYSQL_URL`, `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD`, `POLYDUB_WORKER_URL`, `GEMINI_API_KEY`, `GEMINI_MODEL`, and `HF_TOKEN`. `GEMINI_API_KEY` is used for translation; `HF_TOKEN` is a Hugging Face token. Before transcription, accept the terms for the Hugging Face models used by the worker and provide the token. The model/cache volume is persistent.

## API

- `POST /api/jobs` — create a job with `sourceUrl`, `languages`, and optional `numSpeakers`.
- `GET /api/jobs?page=0&size=100` — list jobs.
- `GET /api/jobs/{id}` — poll one job.
- `GET /api/jobs/{id}/output/{lang}` — stream a completed output.

## Local tests and Git hook

```powershell
python -m pytest worker\tests
cd api; .\mvnw.cmd test
git config core.hooksPath .githooks
```

The hook runs Spotless and Ruff on staged changes.

## Limitations

Processing is CPU-heavy and long videos are better suited to a GPU environment. Original audio is replaced, so laughter and background sound are lost. Marathi ASR and edge-tts availability may vary. This project is for the owner's recordings; use only content for which you have permission.

## Demo

Demo video: _placeholder_
