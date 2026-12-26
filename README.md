# PolyDub

PolyDub dubs my own interview recordings into English, Hindi and Marathi, with a separate voice per speaker.

The Python worker handles media processing first; a Spring Boot API will be added later to manage jobs and dispatch the worker.

## Git hooks

Enable the repository pre-commit formatter once:

```powershell
git config core.hooksPath .githooks
```

The hook runs Spotless in `api/` and Ruff using `.venv` in `worker/`. It re-stages only paths that were already staged and blocks the commit if either formatter fails.

## Step 1

Prerequisites: Python 3.11, `ffmpeg` on `PATH`, and Deno on `PATH`.

From the repository root on Windows, in order:

```powershell
py -3.11 -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r worker\requirements.txt
python -m pip install -e worker
python -m pytest worker\tests
python -m dubber.cli ingest "https://youtu.be/FbqLIwpj7uU" --out work
```

## Step 2: transcription and diarization

Install ML dependencies separately, accept the Hugging Face model terms, and set a token:

```powershell
python -m pip install -r worker\requirements-ml.txt
$env:HF_TOKEN = "your_huggingface_token"
python -m dubber.cli transcribe work\<video-id> --model small --num-speakers 2
# Use --no-vad for noisy clips where speech is being missed.
python -m dubber.cli transcribe work\<video-id> --model small --num-speakers 2 --no-vad
```

The command also writes raw diarization turns to `work/<video-id>/turns.json`.


## Step 3: translation

Create a `.env` file with `GEMINI_API_KEY=your_key`. Optionally set `GEMINI_MODEL`; an empty value defaults to `gemini-3.8-flash`. Then translate to one or more languages:

```powershell
python -m dubber.cli translate work\<video-id> --lang hi --lang mr --gender SPEAKER_00=male
```

Translation groups nearby same-speaker segments before sending them to Gemini and uses formal `aap` style in Hindi and the equivalent formal style in Marathi.

## Step 4: text to speech

Synthesize translated segments with automatic gender estimation, or override a speaker:

```powershell
python -m dubber.cli tts work\<video-id> --lang hi --lang mr --gender SPEAKER_00=female
```

## Step 5: time-fit, mix, and mux

Mix existing TTS output and replace the source audio:

```powershell
python -m dubber.cli mix work\<video-id> --lang hi --lang mr
python -m dubber.cli dub "https://youtu.be/FbqLIwpj7uU" --lang hi --lang mr --out work
```

Step 5 uses the system `ffmpeg` and `ffprobe`; no additional Python dependencies are required. Original audio is replaced completely, so laughter and background sound are lost.

## Step 7: FastAPI wrapper

Run the API locally on loopback:

```powershell
python -m uvicorn dubber.api:app --host 127.0.0.1 --port 8000
```

Submit a YouTube job with `POST /jobs` using JSON such as `{"url":"https://youtu.be/FbqLIwpj7uU","languages":["hi","mr"]}`, then poll `GET /jobs/<id>` and download `GET /jobs/<id>/output/<lang>` when complete.

## Step 8a: Spring Boot API

Create the MySQL database, then run the API from `api/`:

```powershell
mysql -u root -p -e "CREATE DATABASE polydub; CREATE USER 'polydub'@'localhost' IDENTIFIED BY 'your_password'; GRANT ALL PRIVILEGES ON polydub.* TO 'polydub'@'localhost'; FLUSH PRIVILEGES;"
$env:MYSQL_URL = "jdbc:mysql://localhost:3306/polydub"
$env:MYSQL_USER = "polydub"
$env:MYSQL_PASSWORD = "your_password"
cd api
.\mvnw.cmd spring-boot:run
```

The API exposes `POST /api/jobs`, `GET /api/jobs/{id}`, paged `GET /api/jobs`, and streamed downloads at `GET /api/jobs/{id}/output/{lang}`. For example:

```powershell
Invoke-WebRequest http://127.0.0.1:8080/api/jobs/<job-id>/output/hi -OutFile output-hi.mp4
```

## Step 8b: worker dispatch

Run the Python worker and Spring API together. The API defaults to `http://127.0.0.1:8000`; override it with `POLYDUB_WORKER_URL` if needed.

```powershell
# Terminal 1
python -m uvicorn dubber.api:app --host 127.0.0.1 --port 8000
# Terminal 2, after configuring MySQL
cd api
.\mvnw.cmd spring-boot:run
```

## Step 9: Docker Compose

Copy `.env.example` to `.env`, set `MYSQL_PASSWORD` and `MYSQL_ROOT_PASSWORD`, and add any required model/API secrets. Then run:

```powershell
docker compose config -q
docker compose up --build -d
docker compose ps
```

The API is available at `http://127.0.0.1:8080`; MySQL and the worker are internal services. Submit jobs with `POST /api/jobs` as described above. Job files and model caches use named volumes.
