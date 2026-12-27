# PolyDub

[![CI](https://github.com/dev-saheblalshaikh/polydub/actions/workflows/ci.yml/badge.svg)](https://github.com/dev-saheblalshaikh/polydub/actions/workflows/ci.yml)

PolyDub accepts the owner's YouTube interview recordings after session-cookie signup/login, optionally dubs a selected start/end range, transcribes and diarizes it, translates speech to English/Hindi/Marathi, synthesizes preset per-speaker voices, and serves owner-only downloadable dubbed videos through a small web UI.

[![PolyDub demo](https://img.youtube.com/vi/t1LAJoYw5Xc/maxresdefault.jpg)](https://youtu.be/t1LAJoYw5Xc)

![PolyDub job list](docs/screenshot.png)

## Features

- Dub a YouTube video into English, Hindi and Marathi.
- Per-speaker voices: speakers are identified and each gets a preset voice.
- Optional start/end range, so only part of a video is dubbed.
- Live job progress, with elapsed time while running and total processing time when finished.
- Session-cookie signup/login; each user sees and downloads only their own jobs.
- Play or download each dubbed video from the web UI.

## How it works

Download the video, transcribe and identify speakers, translate each segment, synthesize voices, then mix the new audio into the video.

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

## Design decisions

- **Separate worker service.** The API stays small and responsive while the CPU-heavy media and ML work runs in a single FastAPI worker.
- **Polling instead of a queue.** The API's dispatcher submits queued jobs to the worker and polls running ones every few seconds. This is simple and enough for a single-worker setup.
- **Real finish time.** The worker reports `finished_at` from the timestamps of the output files, and the API stores it as `finishedAt`. `updatedAt` changes on any save, so it can't be used to measure how long a job took.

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
- `GET /api/jobs/{id}` — poll one job. The response includes `createdAt` and, once the job is DONE or FAILED, `finishedAt`; total time is `finishedAt − createdAt`. `finishedAt` is `null` for older jobs whose worker files no longer exist, and the UI shows `—` for them.
- `GET /api/jobs/{id}/outputs` — list output languages whose files are still available.
- `GET /api/jobs/{id}/output/{lang}` — stream a completed output.

## Local tests and Git hook

```powershell
python -m pytest worker\tests
cd api; .\mvnw.cmd test
git config core.hooksPath .githooks
```

The hook runs Spotless and Ruff on staged changes.

## Troubleshooting

- **Transcription or speaker detection fails:** accept the terms for the gated Hugging Face models (`pyannote/speaker-diarization-community-1`) and set `HF_TOKEN`.
- **Translation fails:** check `GEMINI_API_KEY` and `GEMINI_MODEL`.
- **Download or audio errors:** make sure `ffmpeg` and Deno are installed and on `PATH` (without Docker).
- **Compose refuses to start:** `MYSQL_PASSWORD` and `MYSQL_ROOT_PASSWORD` must be set in `.env`.
- **A card shows `—` for total time:** the job finished before `finishedAt` was recorded and its worker files are gone, so the real finish time can't be recovered.
- **A finished job's video is missing:** the worker's job files were deleted or the volume was reset; the job record stays but its outputs are no longer available.

## Limitations

Processing is CPU-heavy and long videos are better suited to a GPU environment. Original audio is replaced, so laughter and background sound are lost. Marathi ASR and edge-tts availability may vary. This project is for the owner's recordings; use only content for which you have permission.

## Demo

Demo video: https://youtu.be/t1LAJoYw5Xc