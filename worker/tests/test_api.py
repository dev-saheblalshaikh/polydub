import json
import os
import subprocess
import time
import pytest
from pathlib import Path
from unittest.mock import patch

from fastapi.testclient import TestClient

from dubber.api import JobStore, create_app
from dubber.cli import _progress


def _wait_for_status(client: TestClient, job_id: str, status: str) -> dict:
    for _ in range(30):
        result = client.get(f"/jobs/{job_id}").json()
        if result["status"] == status:
            return result
        time.sleep(0.01)
    return result


def test_job_validation(tmp_path: Path):
    client = TestClient(create_app(tmp_path / "jobs"))
    assert (
        client.post("/jobs", json={"url": "local.mp4", "languages": ["hi"]}).status_code
        == 422
    )
    assert (
        client.post(
            "/jobs", json={"url": "https://youtu.be/x", "languages": []}
        ).status_code
        == 422
    )
    assert (
        client.post(
            "/jobs", json={"url": "https://youtu.be/x", "languages": ["xx"]}
        ).status_code
        == 422
    )
    assert (
        client.post(
            "/jobs", json={"url": "https://example.com/x", "languages": ["hi"]}
        ).status_code
        == 422
    )
    assert (
        client.post(
            "/jobs",
            json={
                "url": "https://youtu.be/x",
                "languages": ["hi"],
                "start_seconds": 10,
                "end_seconds": 10,
            },
        ).status_code
        == 422
    )


def test_job_status_download_and_failure(tmp_path: Path):
    def completed(command, **kwargs):
        output_root = Path(command[command.index("--out") + 1])
        output_root.joinpath("video-id").mkdir(parents=True, exist_ok=True)
        output_root.joinpath("video-id", "output.hi.mp4").write_bytes(b"video")
        return subprocess.CompletedProcess(command, 0, "", "")

    with patch("dubber.api.subprocess.run", side_effect=completed) as run:
        client = TestClient(create_app(tmp_path / "jobs"))
        response = client.post(
            "/jobs",
            json={
                "url": "https://youtu.be/x",
                "languages": ["hi"],
                "genders": {"A": "female"},
            },
        )
        assert response.status_code == 202
        job_id = response.json()["id"]
        assert _wait_for_status(client, job_id, "DONE")["status"] == "DONE"
        command = run.call_args.args[0]
        assert command[:4] == [command[0], "-m", "dubber.cli", "dub"]
        assert "--out" in command
        assert "A=female" in command

    with patch(
        "dubber.api.subprocess.run",
        return_value=subprocess.CompletedProcess([], 1, "", "bad input"),
    ):
        client = TestClient(create_app(tmp_path / "failed"))
        job_id = client.post(
            "/jobs", json={"url": "https://youtu.be/x", "languages": ["en"]}
        ).json()["id"]
        result = _wait_for_status(client, job_id, "FAILED")
        assert result["error"] == "bad input"


def test_job_status_includes_progress_and_stage(tmp_path: Path):
    client = TestClient(create_app(tmp_path / "jobs"))
    response = client.post(
        "/jobs", json={"url": "https://youtu.be/x", "languages": ["hi"]}
    )
    job = client.get(f"/jobs/{response.json()['id']}").json()
    assert job["progress"] == 0
    assert job["stage"] == "queued"


def test_progress_write_permission_error_does_not_fail_job(tmp_path: Path, monkeypatch):
    target = tmp_path / "progress.json"
    monkeypatch.setenv("POLYDUB_PROGRESS_FILE", str(target))

    def denied(*args, **kwargs):
        raise PermissionError("locked")

    monkeypatch.setattr(Path, "write_text", denied)
    _progress(50, "voicing")


def test_output_download_and_path_validation(tmp_path: Path):
    root = tmp_path / "jobs"
    client = TestClient(create_app(root))
    job_id = "a" * 32
    job_dir = root / job_id
    job_dir.mkdir(parents=True)
    (job_dir / "job.json").write_text(
        json.dumps({"id": job_id, "status": "DONE", "error": None})
    )
    (job_dir / "video-id").mkdir()
    (job_dir / "video-id" / "output.hi.mp4").write_bytes(b"video")
    assert client.get(f"/jobs/{job_id}/output/hi").status_code == 200
    assert client.get(f"/jobs/{job_id}/output/mr").status_code == 404
    assert client.get("/jobs/not-valid/output/hi").status_code == 404


def test_job_status_lists_existing_outputs(tmp_path: Path):
    root = tmp_path / "jobs"
    client = TestClient(create_app(root))
    job_id = "b" * 32
    job_dir = root / job_id
    job_dir.mkdir(parents=True)
    (job_dir / "job.json").write_text(
        json.dumps({"id": job_id, "status": "DONE", "languages": ["hi", "mr"]})
    )
    (job_dir / "output.hi.mp4").write_bytes(b"video")
    result = client.get(f"/jobs/{job_id}")
    assert result.json()["outputs"] == ["hi"]


def test_finished_at_uses_newest_output_mtime(tmp_path: Path):
    root = tmp_path / "jobs"
    client = TestClient(create_app(root))
    job_id = "c" * 32
    job_dir = root / job_id
    job_dir.mkdir(parents=True)
    (job_dir / "job.json").write_text(
        json.dumps({"id": job_id, "status": "DONE", "languages": ["hi", "mr"]})
    )
    for language, timestamp in (("hi", 1000), ("mr", 2000)):
        output = job_dir / f"output.{language}.mp4"
        output.write_bytes(b"video")
        os.utime(output, (timestamp, timestamp))
    assert (
        client.get(f"/jobs/{job_id}")
        .json()["finished_at"]
        .startswith("1970-01-01T00:33:20")
    )


def test_failed_finished_at_uses_job_mtime(tmp_path: Path):
    root = tmp_path / "jobs"
    client = TestClient(create_app(root))
    job_id = "d" * 32
    job_dir = root / job_id
    job_dir.mkdir(parents=True)
    job_file = job_dir / "job.json"
    job_file.write_text(json.dumps({"id": job_id, "status": "FAILED"}))
    os.utime(job_file, (3000, 3000))
    assert (
        client.get(f"/jobs/{job_id}")
        .json()["finished_at"]
        .startswith("1970-01-01T00:50:00")
    )


def test_success_without_requested_output_is_failed(tmp_path: Path):
    with patch(
        "dubber.api.subprocess.run",
        return_value=subprocess.CompletedProcess([], 0, "", ""),
    ):
        client = TestClient(create_app(tmp_path / "jobs"))
        job_id = client.post(
            "/jobs", json={"url": "https://youtu.be/x", "languages": ["mr"]}
        ).json()["id"]
        result = _wait_for_status(client, job_id, "FAILED")
    assert result["error"] == "Missing output for language(s): mr"


def test_restart_marks_unfinished_failed(tmp_path: Path):
    root = tmp_path / "jobs"
    job_id = "b" * 32
    job_dir = root / job_id
    job_dir.mkdir(parents=True)
    (job_dir / "job.json").write_text(
        json.dumps({"id": job_id, "status": "RUNNING", "error": None})
    )
    client = TestClient(create_app(root))
    result = client.get(f"/jobs/{job_id}").json()
    assert result["status"] == "FAILED"
    assert "restart" in result["error"]


def test_job_read_retries_permission_error(tmp_path: Path, monkeypatch):
    root = tmp_path / "jobs"
    path = root / ("c" * 32) / "job.json"
    path.parent.mkdir(parents=True)
    path.write_text(json.dumps({"id": "c" * 32, "status": "DONE"}))
    original = Path.read_text
    attempts = {"count": 0}

    def flaky(self, *args, **kwargs):
        if self == path and attempts["count"] < 2:
            attempts["count"] += 1
            raise PermissionError("locked")
        return original(self, *args, **kwargs)

    monkeypatch.setattr(Path, "read_text", flaky)
    client = TestClient(create_app(root))
    assert client.get(f"/jobs/{'c' * 32}").status_code == 200
    assert attempts["count"] == 2


def test_job_replace_retries_permission_error(tmp_path: Path, monkeypatch):
    root = tmp_path / "jobs"
    path = root / ("d" * 32) / "job.json"
    path.parent.mkdir(parents=True)
    path.write_text(json.dumps({"id": "d" * 32, "status": "RUNNING"}))
    original = Path.replace
    attempts = {"count": 0}

    def flaky(self, target, *args, **kwargs):
        if target == path and attempts["count"] < 2:
            attempts["count"] += 1
            raise PermissionError("locked")
        return original(self, target, *args, **kwargs)

    monkeypatch.setattr(Path, "replace", flaky)
    client = TestClient(create_app(root))
    assert client.get(f"/jobs/{'d' * 32}").json()["status"] == "FAILED"
    assert attempts["count"] == 2


def test_job_read_permission_error_exhausts_retries(tmp_path: Path, monkeypatch):
    path = tmp_path / "job.json"
    path.write_text("{}")
    monkeypatch.setattr(
        Path,
        "read_text",
        lambda *args, **kwargs: (_ for _ in ()).throw(PermissionError("locked")),
    )
    with pytest.raises(PermissionError):
        JobStore._read_job(path)


def test_job_replace_permission_error_exhausts_retries(tmp_path: Path, monkeypatch):
    path = tmp_path / "job.json"
    monkeypatch.setattr(
        Path,
        "replace",
        lambda *args, **kwargs: (_ for _ in ()).throw(PermissionError("locked")),
    )
    with pytest.raises(PermissionError):
        JobStore._write_job(path, {})
