# PolyDub

PolyDub dubs my own interview recordings into English, Hindi and Marathi, with a separate voice per speaker.

The Python worker handles media processing first; a Spring Boot API will be added later to manage jobs and dispatch the worker.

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
