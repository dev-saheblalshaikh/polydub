# PolyDub: Project Context

Single source of truth. Update after every step.

## Goal
Dub the owner's own interview screen recordings (uploaded on YouTube) into English, Hindi and Marathi. Voice changes per speaker (male/female). Personal and portfolio project, not commercial. Zero budget: no paid APIs, no GPU on the laptop.

## Architecture
```
Client -> Spring Boot API (jobs, MySQL, status) -> queue/async dispatch
       -> Python worker (FastAPI): ingest -> ASR -> diarize -> translate -> TTS -> sync/mix -> mux
       -> output file served back by the API
```

Python worker is built first as a CLI. Spring Boot wraps it later.

## Stack
- Python: yt-dlp, ffmpeg, faster-whisper, pyannote.audio, Gemini API (free tier), edge-tts, pydantic, pytest
- Java: Spring Boot, MySQL, Flyway, Docker Compose
- Processing of full videos: Colab/Kaggle GPU. Local dev on small clips (CPU).
- Deploy target: GitHub + demo video; optional HF Space (Gradio) or Oracle free VM

## Key decisions
| # | Decision | Why |
|---|---|---|
| 1 | Own videos only | Avoids YouTube ToS and consent issues |
| 2 | Preset gender voices, no cloning | Cloning needs GPU, low value here |
| 3 | edge-tts for TTS | Free, has hi-IN and mr-IN male/female voices; unofficial, may break |
| 4 | Glossary in translation prompt | Keep tech terms (Spring Boot, HashMap) in English |
| 5 | Python first, Java wrapper later | ML libs are Python; Java shows backend skills |

## Roadmap
| Step | Deliverable | Status | Commit |
|---|---|---|---|
| 1 | Skeleton + ingest CLI (yt-dlp, ffmpeg) + tests + CI | DONE | cd1bc2f |
| 2 | ASR + diarization -> segments JSON | DONE | 49b5f8e |
| 3 | Translation (Gemini, glossary) EN/HI/MR | DONE | 122f9fd |
| 4 | TTS (edge-tts), gender -> voice mapping | DONE | 30a5fbf |
| 5 | Time-fit, mix, mux; end-to-end CLI | DONE | 01c72f4 |
| 6 | Colab notebook, test cleanup | POSTPONED | |
| 7 | FastAPI worker wrapper | DONE | bf1533a |
| 8a | Spring Boot API skeleton + MySQL + Flyway | DONE | 6a5d210 |
| 8b | Spring Boot worker dispatch | DONE | 14f28e5 |
| 8c | Spring Boot production hardening | DONE | |
| 9 | Docker Compose | DONE | |
| 10 | CI, README, demo video, deployment, final project doc | DONE except demo video | |

## Data contracts
- `Segment`: start, end, speaker, text, translation (optional)
- `JobManifest`: source, work_dir, audio_path
- Work dir layout: `work/<video_id>/{source.mp4, audio.wav, manifest.json, ...}`

## Build log
- Step 1: Built typed ingest helpers, Pydantic v2 contracts, ingest CLI, pytest coverage, and GitHub Actions CI. Tests: `4 passed`.
- Step 1 follow-up: Fixed yt-dlp format selection for video-only/audio-only streams and enabled Deno/EJS remote components. Deno and ffmpeg must be on PATH; Deno absence logs a warning.
- Cleanup commit 9f6e9ca: removed cached egg-info artifacts. Tests: `8 passed`.
- Step 2: Added lazy faster-whisper transcription, pyannote community-1 diarization, speaker/time-based segment merging, CLI output, and isolated tests.
- Step 3: Added Gemini translation with 20-segment batches, JSON validation/retries, glossary preservation, sentence-aware merging, and repeatable translation CLI targets.
- Step 4: Added lazy pitch-based gender estimation, language voice mapping, pitch offsets, edge-TTS synthesis manifests, and repeatable TTS CLI targets. Tests use fake pitch/TTS functions.
- Transcription diagnostics: added `--no-vad`, saved raw diarization turns to `turns.json`, and smoothed isolated middle-word speaker flips.
- Commit 6589e99: retried Edge TTS connection errors.
- Commit 3fada1c: added the VAD toggle and transcription diagnostics.
- Fixed zero-length-word diarization fallback to use the true gap to each turn.
- Step 5: Added pure timing planning, silence-trimmed WAV fitting, wave-based assembly, AAC muxing, and the end-to-end `dub` command using only ffmpeg, ffprobe, and stdlib wave.
- Translation now propagates inferred or overridden speaker gender to Gemini so Hindi and Marathi grammatical forms agree with each speaker.
- Translation groups nearby same-speaker segments for context without modifying `segments.json`; formal address is requested for Hindi and Marathi.
- Step 7: Added a single-worker FastAPI job wrapper with durable status, restart recovery, strict URL/output validation, and subprocess-based CLI dispatch. Added `fastapi`/`uvicorn` for the API and `httpx` for TestClient tests.
- Step 5 follow-up: 5a62d96.
- Step 8a: Added the Spring Boot 4.2.1 Java 25 API skeleton with JPA, Flyway, MySQL, H2 MockMvc tests, and environment-based database configuration. The Flyway starter provides migration auto-configuration; H2 validates the real migration against the entity in tests.
- Step 8b: Added a RestClient worker integration and fixed-delay DB poller for queued submission and running-job status updates. Added `spring-boot-starter-restclient` because the API needs an HTTP client for worker dispatch.
- Step 8b follow-up: Worker IDs are opaque strings, with V3 widening the already-applied worker ID column; ambiguous successful POST responses fail permanently to prevent resubmission, while refused connections remain retryable.
- Step 8c: Added streamed worker output downloads, field-specific request errors, capped descending page DTOs, and configurable dispatcher tests.
- CI follow-up: Made FastAPI `job.json` status updates atomic to prevent polling an empty file during background-worker writes. Tests: `50 passed`.
- Step 8c completion: Added worker output preflight/status handling, long-lived streamed downloads, one-hour async request timeout, field-specific 400 errors, isolated capped paging, and bounded Windows file-lock retries. Tests: Java `10 passed`; Python `50 passed`.
- Step 8c follow-up: Reworked output downloads to one retained worker response with forwarded length and added streaming/error and file-lock retry coverage. Tests: Java `11 passed`; Python `52 passed`. Step remains IN PROGRESS pending final review.
- Step 8c test follow-up: Added retained-response, local worker failure, async MockMvc, and lock-retry exhaustion coverage. Python tests: `54 passed`; Java local-server test execution still needs completion. Step remains IN PROGRESS.
- Step 8c test fix: Flushed the truncated-body stub before closing it. Tests: Java `20 passed`; Python `54 passed`. Step remains IN PROGRESS.
- Formatting tooling: Added Spotless 3.1.0 with google-java-format 1.28.0 (AOSP style, Java 25 compatible) for `api/`, Ruff 0.8.6 for `worker/`, and `.editorconfig`. Commands: `mvn spotless:apply`, `mvn spotless:check`, `ruff format .`, and `ruff format --check .`.
- Formatting follow-up: Formatted all existing Java and Python files. Checks passed: Spotless, Ruff, Java `20 passed`, Python `54 passed`.
- Step 8c test coverage: Added isolated validation, malformed-request, UUID, newest-first paging, and page-size cap tests. Tests: Java `26 passed`; Python `54 passed`. Step remains IN PROGRESS.
- Git hook tooling: Added `.githooks/pre-commit` and README setup instructions; it runs Spotless and Ruff, then re-stages only previously staged paths.
- Step 9: Added Docker Compose services for MySQL 8.4, the worker, and the API; added non-root multi-stage/runtime images, internal networking, named data/cache volumes, and localhost-only API publishing. Compose injects secrets from `.env` and overrides service URLs. Checks and live Docker smoke test recorded below.
- Step 9 build log: Compose configuration passed; images built successfully; MySQL and worker started; API initially required freeing host port 8080. A job completed after CPU TorchAudio and cache-permission fixes, and the output download path was verified.
- Step 9 verification follow-up: Stopped the existing `polydub` stack and created fresh `polydub-test` volumes; Compose built and started all three services with MySQL healthy. Job/download and down/up re-download could not complete because Docker Desktop's daemon became unavailable during the API smoke test.
- Step 9 follow-up: Added `unzip` to the worker image because Deno's installer requires it on the Debian base image.
- Step 9 follow-up: Initialized and assigned ownership of the worker Hugging Face and Torch cache directories so the non-root worker can use the named model-cache volume.
- Step 9 follow-up: Install both Torch and TorchAudio from the CPU-only PyTorch index to keep torchaudio compatible with the CPU worker image.
- Step 10: Added a framework-free static web UI for job creation, polling, validation errors, blob playback, and downloads. Added a root-page MockMvc test; no API behavior or dependencies changed.
- Step 10 follow-up: Confirmed the five-second refresh replaced the job list containing the active video. Moved playback to one shared player outside the refreshed list; refreshes now leave its element, source, and object URL untouched.
- Step 11: Added atomic worker stage/progress files, API persistence and polling, progress fields in responses, and UI progress bars with playback error reporting. Added Java/Python coverage and corrected the static root-page test.
- Step 12: Improved the UI layout, scroll/state-preserving refresh, failed-job filtering, sticky mobile player, close control, and elapsed-time display. Job responses now sanitize common failure messages while retaining full database errors; added Java coverage.
- Step 12 follow-up: Progress-file writes now retry transient Windows permission errors and log/continue after exhaustion so progress reporting cannot fail a dubbing job. Added a regression test.
- Step 12 follow-up: Fixed failed-job error rendering, mobile player stickiness, and narrowed friendly-error matching to specific YouTube, yt-dlp, and TTS signatures; added realistic stderr coverage including Gemini 503.
- Step 13: Added stage-aware friendly failure messages based on worker error patterns, plus a responsive PolyDub video-platform UI with persistent theme choice, SVG favicon, thumbnails, and preserved player/list state.
- Step 14: Restyled job thumbnails as compact responsive cards, added YouTube ID parsing for youtu.be/watch/shorts URLs, dark scrollbar/progress styling, hid zero-progress FAILED bars, and mapped the distinct FAILED database tail errors to friendly messages. Rewrote README with current architecture, stack, Compose variables, API, tests, hook, limitations, and demo placeholder. Tests/checks/build recorded below.
- Step 15: Added worker output availability reporting and Java `/outputs` handling, cached UI output checks and unavailable-file messaging, safer mobile player sizing, FAILED progress/stage persistence, exact HF token matching, a P favicon, and no-Docker run instructions. Python tests passed; API image compiled and Compose restarted; Spotless session produced no output before timeout.
- Step 16: Added optional start/end time ranges through the UI, Java persistence/API, worker dispatch, and CLI. Ranges are validated and source video is trimmed with ffmpeg re-encoding before extraction; added range tests and README API documentation. Python tests: 58 passed. Maven/Spotless and Docker were blocked by the local environment during verification.
- Final cleanup: added Java output-endpoint coverage, worker invalid-range coverage, formatted range labels, reconciled README endpoints and commands, and completed the implementation.
- Final verification: Python `58 passed`; Ruff format check passed. Maven produced no output and could not complete in this environment, so Spotless and Docker were not run.
- Step 17: Added BCrypt session-cookie authentication, CSRF cookie/header protection, signup/login/logout/me endpoints, owner-only job access, user/job Flyway migration, auth pages, and authentication tests. The dispatcher remains independent of request authentication.
- Step 17 follow-up: Fixed real-user/CSRF test setup, raw XSRF cookie handling, duplicate-email 409 responses, and the non-DONE outputs test. Ruff passed; Maven produced no output and was stopped.
- Step 18: Added worker-derived `finished_at` timestamps, V7 persistence, dispatcher fallback/immutability, idempotent startup backfill, UI duration formatting, and focused tests. Python tests: 60 passed. Maven produced no output and was stopped; Spotless could not run.

## Open issues
- Marathi ASR accuracy may be weak: needs manual check.
- Marathi TTS voices: confirm edge-tts availability at Step 4.
- On short clips with laughter and overlap (`s-1eJMrSF1c`), Whisper medium drops lines even with `--no-vad`, and diarization merges two speakers. Accepted as a known limitation for now.
- No public deployment: despite session authentication, the ML worker is heavy and the project remains local/portfolio software.

## Verification notes
- MySQL FAILED error tails observed: torchaudio library load failure; Hugging Face cache permission denied; worker job no longer exists. These are mapped without exposing secrets.
- Commands: `cd worker; python -m pytest tests` ; `cd api; .\\mvnw.cmd test` ; `ruff format --check .` in `worker/` ; `mvn spotless:check` in `api/` ; `docker compose up --build -d`.
- Real limitations: Marathi ASR accuracy may be weak; Marathi TTS availability may vary; full-video processing is CPU-heavy; original audio is replaced, so laughter and background sound are lost. The demo video remains a placeholder.

## Step 2 decision
- Use `pyannote/speaker-diarization-community-1` and pass waveform data loaded by soundfile to avoid pyannote file decoding issues on Windows.

## Step 3 decisions
- Use the `google-genai` client lazily, with no API-version override, and default to `gemini-3.8-flash` when `GEMINI_MODEL` is empty.
- Validate every returned translation ID before writing output.

## Step 4 decisions
- Use median voiced pitch with a 165 Hz threshold and preset neural voices; age-specific child/elderly voices are not supported.

## Step 5 decision
- Replace the original audio completely; laughter and background sound are lost.

## Step 8b decisions
- Use a database poller so job state survives API restarts and remains inspectable.
- Assume a single API instance; multiple dispatchers would require leasing/locking.
- A crash after worker submission but before saving `worker_job_id` can cause a duplicate submission.

## Interview Q&A
- Why a queue/async instead of a blocking request? It keeps long-running media processing out of HTTP request lifetimes, allows status polling, and survives client disconnects.
- Why Python worker + Java API? Python owns the media/ML ecosystem, while Java provides a conventional API, persistence, and job orchestration layer.
