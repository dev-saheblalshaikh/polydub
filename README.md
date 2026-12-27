# PolyDub

PolyDub accepts the owner's YouTube interview recordings after session-cookie signup/login, optionally dubs a selected start/end range, transcribes and diarizes it, translates speech to English/Hindi/Marathi, synthesizes preset per-speaker voices, and serves owner-only downloadable dubbed videos through a small web UI.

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

Compose sets `MYSQL_URL` and `POLYDUB_WORKER_URL` for the API itself.

## Run without Docker

Create a Python virtual environment, install both requirement sets, and install the worker:

```powershell
py -3.11 -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r worker\requirements.txt
python -m pip install -r worker\requirements-ml.txt
python -m pip install -e worker
```

Install `ffmpeg` and Deno on `PATH`. Accept the gated Hugging Face model terms for `pyannote/speaker-diarization-community-1`, then set `HF_TOKEN` and the translation variables. Run a job with `python -m dubber.cli dub "https://youtu.be/..." --lang hi --lang mr --out work`. Start the worker with `python -m uvicorn dubber.api:app --host 127.0.0.1 --port 8000`, configure MySQL and `POLYDUB_WORKER_URL`, then start Spring Boot from `api` with `./mvnw spring-boot:run` (Windows: `.\mvnw.cmd spring-boot:run`).

## API

- `POST /api/auth/signup`, `/login`, `/logout` and `GET /api/auth/me` — session-cookie authentication.
- `POST /api/jobs` — create a job with `sourceUrl`, `languages`, and optional `numSpeakers`.
- `POST /api/jobs` also accepts optional non-negative `startSeconds` and positive `endSeconds`; when supplied, the output contains only that video range.
- `GET /api/jobs?page=0&size=100` — list jobs.
- `GET /api/jobs/{id}` — poll one job.
- `GET /api/jobs/{id}/outputs` — list output languages whose files are still available.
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
