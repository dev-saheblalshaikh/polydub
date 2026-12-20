# PolyDub: Project Context

Single source of truth. Update after every step.

## Goal
Dub the owner's own interview screen recordings (uploaded on YouTube) into English, Hindi and Marathi. Voice changes per speaker (male/female). Personal and portfolio project, not commercial. Zero budget: no paid APIs, no GPU on the laptop.

## Architecture
Client -> Spring Boot API -> Python worker (ingest -> ASR -> diarize -> translate -> TTS -> sync/mix -> mux).

Python worker is built first as a CLI. Spring Boot wraps it later.

## Roadmap
| Step | Deliverable | Status | Commit |
|---|---|---|---|
| 1 | Skeleton + ingest CLI (yt-dlp, ffmpeg) + tests + CI | DONE | |
| 2 | ASR + diarization -> segments JSON | TODO | |
| 3 | Translation (Gemini, glossary) EN/HI/MR | TODO | |
| 4 | TTS (edge-tts), gender -> voice mapping | TODO | |
| 5 | Time-fit, mix, mux; end-to-end CLI | TODO | |

## Data contracts
- `Segment`: start, end, speaker, text, translation (optional)
- `JobManifest`: source, work_dir, audio_path
- Work dir layout: `work/<video_id>/{source.mp4, audio.wav, manifest.json, ...}`

## Build log
- Step 1: Built typed ingest helpers, Pydantic v2 contracts, ingest CLI, pytest coverage, and GitHub Actions CI. Tests: `4 passed`.
- Step 1 follow-up: Fixed yt-dlp format selection for video-only/audio-only streams and enabled Deno/EJS remote components. Deno and ffmpeg must be on PATH; Deno absence logs a warning.

## Open issues
- Marathi ASR accuracy may be weak: needs manual check.
- Marathi TTS voices: confirm edge-tts availability at Step 4.
