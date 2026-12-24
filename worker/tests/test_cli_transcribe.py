import json
from pathlib import Path
from unittest.mock import patch

import pytest

from dubber.cli import main
from dubber.ingest import IngestError


def test_transcribe_missing_manifest(tmp_path: Path, monkeypatch):
    monkeypatch.setattr("sys.argv", ["dubber", "transcribe", str(tmp_path)])
    with patch("dubber.cli.logger.error") as error:
        assert main() == 1
    error.assert_called_once()
    assert "Manifest not found" in error.call_args.args[0]


def test_transcribe_missing_token(tmp_path: Path, monkeypatch):
    (tmp_path / "manifest.json").write_text(json.dumps({"audio_path": str(tmp_path / "audio.wav")}))
    (tmp_path / "audio.wav").write_bytes(b"audio")
    monkeypatch.delenv("HF_TOKEN", raising=False)
    monkeypatch.setattr("sys.argv", ["dubber", "transcribe", str(tmp_path)])
    with patch("dubber.cli._load_dotenv"), patch("dubber.cli.logger.error") as error, patch(
        "dubber.asr.transcribe_audio"
    ) as transcribe:
        assert main() == 1
    transcribe.assert_not_called()
    assert "HF_TOKEN is required" in error.call_args.args[0]


def test_transcribe_asr_failure_is_logged(tmp_path: Path, monkeypatch):
    (tmp_path / "manifest.json").write_text(json.dumps({"audio_path": str(tmp_path / "audio.wav")}))
    (tmp_path / "audio.wav").write_bytes(b"audio")
    monkeypatch.setenv("HF_TOKEN", "test-token")
    monkeypatch.setattr("sys.argv", ["dubber", "transcribe", str(tmp_path)])
    with patch("dubber.cli._load_dotenv"), patch(
        "dubber.asr.transcribe_audio", side_effect=ValueError("corrupt audio")
    ), patch("dubber.cli.logger.error") as error:
        assert main() == 1
    assert "Transcription or diarization failed: corrupt audio" in error.call_args.args[0]
