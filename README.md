# PolyDub

PolyDub dubs my own interview recordings into English, Hindi and Marathi, with a separate voice per speaker.

The Python worker handles media processing first; a Spring Boot API will be added later to manage jobs and dispatch the worker.

## Step 1

From the repository root on Windows:

```powershell
py -3.11 -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r worker\requirements.txt
python -m pytest worker\tests
python -m pip install -e worker
python -m dubber.cli ingest .\recording.mp4 --out work
```

`ffmpeg` must be installed and available on `PATH` for the CLI.
