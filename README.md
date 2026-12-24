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

## Step 2: transcription and diarization

Install ML dependencies separately, accept the Hugging Face model terms, and set a token:

```powershell
python -m pip install -r worker\requirements-ml.txt
$env:HF_TOKEN = "your_huggingface_token"
python -m dubber.cli transcribe work\<video-id> --model small --num-speakers 2
```
