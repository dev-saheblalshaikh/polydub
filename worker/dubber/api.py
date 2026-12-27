import json
import os
import queue
import re
import subprocess
import sys
import threading
import time
from datetime import datetime, timezone
import uuid
from pathlib import Path
from typing import Any
from urllib.parse import urlparse

from fastapi import BackgroundTasks, FastAPI, HTTPException
from fastapi.responses import FileResponse
from pydantic import BaseModel, Field, model_validator

LANGUAGES = {"en", "hi", "mr"}
YOUTUBE_HOSTS = {"youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be"}
JOB_ID = re.compile(r"^[a-f0-9]{32}$")


class JobRequest(BaseModel):
    url: str
    languages: list[str] = Field(min_length=1)
    num_speakers: int | None = None
    genders: dict[str, str] = Field(default_factory=dict)
    start_seconds: int | None = Field(default=None, ge=0)
    end_seconds: int | None = Field(default=None, gt=0)

    @model_validator(mode="after")
    def _validate_range(self) -> "JobRequest":
        end = self.end_seconds
        start = self.start_seconds or 0
        if end is not None and end <= start:
            raise ValueError("end_seconds must be greater than start_seconds")
        return self


class JobStore:
    _LOCK_RETRIES = 10
    _LOCK_DELAY = 0.05

    def __init__(self, root: Path):
        self.root = root
        self.root.mkdir(parents=True, exist_ok=True)
        self.pending: queue.Queue[tuple[str, JobRequest]] = queue.Queue()
        self.worker = threading.Thread(target=self._run, daemon=True)
        self.worker.start()
        self._recover()

    def _recover(self) -> None:
        for path in self.root.glob("*/job.json"):
            try:
                job = self._read_job(path)
            except (OSError, json.JSONDecodeError):
                continue
            if job.get("status") in {"QUEUED", "RUNNING"}:
                job.update(status="FAILED", error="Job interrupted by worker restart")
                self._write_job(path, job)

    def create(self, request: JobRequest) -> str:
        job_id = uuid.uuid4().hex
        job_dir = self.root / job_id
        job_dir.mkdir()
        job = {
            "id": job_id,
            "status": "QUEUED",
            "error": None,
            "languages": request.languages,
            "progress": 0,
            "stage": "queued",
        }
        self._write_job(job_dir / "job.json", job)
        self.pending.put((job_id, request))
        return job_id

    def _update(self, job_id: str, **values: Any) -> None:
        path = self.root / job_id / "job.json"
        job = self._read_job(path)
        job.update(values)
        self._write_job(path, job)

    @staticmethod
    def _write_job(path: Path, job: dict[str, Any]) -> None:
        temporary = path.with_name(f".{path.name}.{uuid.uuid4().hex}.tmp")
        for attempt in range(JobStore._LOCK_RETRIES):
            try:
                temporary.write_text(json.dumps(job, indent=2), encoding="utf-8")
                temporary.replace(path)
                return
            except PermissionError:
                if attempt + 1 == JobStore._LOCK_RETRIES:
                    raise
                time.sleep(JobStore._LOCK_DELAY)
            finally:
                temporary.unlink(missing_ok=True)

    @staticmethod
    def _read_job(path: Path) -> dict[str, Any]:
        for attempt in range(JobStore._LOCK_RETRIES):
            try:
                return json.loads(path.read_text(encoding="utf-8"))
            except PermissionError:
                if attempt + 1 == JobStore._LOCK_RETRIES:
                    raise
                time.sleep(JobStore._LOCK_DELAY)
        raise RuntimeError("unreachable")

    def _run(self) -> None:
        while True:
            job_id, request = self.pending.get()
            try:
                self._update(
                    job_id, status="RUNNING", error=None, progress=0, stage="queued"
                )
                environment = os.environ.copy()
                environment["POLYDUB_PROGRESS_FILE"] = str(
                    self.root / job_id / "progress.json"
                )
                command = [
                    sys.executable,
                    "-m",
                    "dubber.cli",
                    "dub",
                    request.url,
                    "--out",
                    str(self.root / job_id),
                ]
                for language in request.languages:
                    command.extend(["--lang", language])
                if request.num_speakers is not None:
                    command.extend(["--num-speakers", str(request.num_speakers)])
                for speaker, gender in request.genders.items():
                    command.extend(["--gender", f"{speaker}={gender}"])
                if request.start_seconds is not None:
                    command.extend(["--start", str(request.start_seconds)])
                if request.end_seconds is not None:
                    command.extend(["--end", str(request.end_seconds)])
                result = subprocess.run(
                    command,
                    check=False,
                    capture_output=True,
                    text=True,
                    env=environment,
                )
                if result.returncode:
                    error = (
                        result.stderr or result.stdout or "dub command failed"
                    ).strip()[-500:]
                    self._update(job_id, status="FAILED", error=error)
                else:
                    missing = [
                        language
                        for language in request.languages
                        if self.output_path(job_id, language) is None
                    ]
                    if missing:
                        self._update(
                            job_id,
                            status="FAILED",
                            error=f"Missing output for language(s): {', '.join(missing)}",
                        )
                    else:
                        self._update(
                            job_id,
                            status="DONE",
                            error=None,
                            progress=100,
                            stage="done",
                        )
            except Exception as exc:
                self._update(job_id, status="FAILED", error=str(exc)[-500:])
            finally:
                self.pending.task_done()

    def output_path(self, job_id: str, language: str) -> Path | None:
        job_dir = (self.root / job_id).resolve()
        candidates = [
            job_dir / f"output.{language}.mp4",
            *job_dir.glob(f"*/output.{language}.mp4"),
        ]
        for candidate in candidates:
            resolved = candidate.resolve()
            if resolved.is_file():
                try:
                    resolved.relative_to(job_dir)
                except ValueError:
                    continue
                return resolved
        return None


def _valid_request(request: JobRequest) -> None:
    parsed = urlparse(request.url)
    if parsed.scheme not in {"http", "https"} or parsed.hostname not in YOUTUBE_HOSTS:
        raise HTTPException(
            status_code=422, detail="url must be a YouTube http/https URL"
        )
    if any(language not in LANGUAGES for language in request.languages):
        raise HTTPException(status_code=422, detail="unsupported language")
    if any(gender not in {"male", "female"} for gender in request.genders.values()):
        raise HTTPException(status_code=422, detail="gender must be male or female")


def create_app(jobs_root: str | Path | None = None) -> FastAPI:
    app = FastAPI()
    store = JobStore(Path(jobs_root or os.getenv("POLYDUB_JOBS_DIR", "work/jobs")))
    app.state.job_store = store

    @app.post("/jobs", status_code=202)
    def create_job(request: JobRequest) -> dict[str, str]:
        _valid_request(request)
        return {"id": store.create(request)}

    @app.get("/jobs/{job_id}")
    def get_job(job_id: str) -> dict[str, Any]:
        if not JOB_ID.fullmatch(job_id):
            raise HTTPException(status_code=404, detail="job not found")
        path = store.root / job_id / "job.json"
        if not path.is_file():
            raise HTTPException(status_code=404, detail="job not found")
        job = store._read_job(path)
        progress_path = path.with_name("progress.json")
        if progress_path.is_file():
            try:
                job.update(store._read_job(progress_path))
            except (OSError, json.JSONDecodeError):
                pass
        job["outputs"] = [
            language
            for language in job.get("languages", [])
            if store.output_path(job_id, language) is not None
        ]
        if job.get("status") == "DONE":
            output_times = [
                path.stat().st_mtime
                for language in job.get("languages", [])
                if (path := store.output_path(job_id, language)) is not None
            ]
            if output_times:
                job["finished_at"] = (
                    datetime.fromtimestamp(max(output_times), timezone.utc)
                    .isoformat()
                    .replace("+00:00", "Z")
                )
        elif job.get("status") == "FAILED":
            job["finished_at"] = (
                datetime.fromtimestamp(path.stat().st_mtime, timezone.utc)
                .isoformat()
                .replace("+00:00", "Z")
            )
        return job

    @app.get("/jobs/{job_id}/output/{lang}")
    def get_output(job_id: str, lang: str) -> FileResponse:
        if not JOB_ID.fullmatch(job_id) or lang not in LANGUAGES:
            raise HTTPException(status_code=404, detail="output not found")
        path = store.output_path(job_id, lang)
        if path is None:
            raise HTTPException(status_code=404, detail="output not ready")
        return FileResponse(path, media_type="video/mp4")

    return app


app = create_app()
