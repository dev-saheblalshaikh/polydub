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
    (tmp_path / "manifest.json").write_text(
        json.dumps({"audio_path": str(tmp_path / "audio.wav")})
    )
    (tmp_path / "audio.wav").write_bytes(b"audio")
    monkeypatch.delenv("HF_TOKEN", raising=False)
    monkeypatch.setattr("sys.argv", ["dubber", "transcribe", str(tmp_path)])
    with (
        patch("dubber.cli._load_dotenv"),
        patch("dubber.cli.logger.error") as error,
        patch("dubber.asr.transcribe_audio") as transcribe,
    ):
        assert main() == 1
    transcribe.assert_not_called()
    assert "HF_TOKEN is required" in error.call_args.args[0]


def test_transcribe_asr_failure_is_logged(tmp_path: Path, monkeypatch):
    (tmp_path / "manifest.json").write_text(
        json.dumps({"audio_path": str(tmp_path / "audio.wav")})
    )
    (tmp_path / "audio.wav").write_bytes(b"audio")
    monkeypatch.setenv("HF_TOKEN", "test-token")
    monkeypatch.setattr("sys.argv", ["dubber", "transcribe", str(tmp_path)])
    with (
        patch("dubber.cli._load_dotenv"),
        patch("dubber.asr.transcribe_audio", side_effect=ValueError("corrupt audio")),
        patch("dubber.cli.logger.error") as error,
    ):
        assert main() == 1
    assert (
        "Transcription or diarization failed: corrupt audio" in error.call_args.args[0]
    )


def test_transcribe_no_vad_and_saves_turns(tmp_path: Path, monkeypatch):
    (tmp_path / "manifest.json").write_text(
        json.dumps({"audio_path": str(tmp_path / "audio.wav")})
    )
    (tmp_path / "audio.wav").write_bytes(b"audio")
    monkeypatch.setenv("HF_TOKEN", "token")
    monkeypatch.setattr("sys.argv", ["dubber", "transcribe", str(tmp_path), "--no-vad"])
    turns = [{"start": 0.0, "end": 1.0, "speaker": "SPEAKER_00"}]
    with (
        patch("dubber.cli._load_dotenv"),
        patch("dubber.asr.transcribe_audio", return_value=("en", [])) as transcribe,
        patch("dubber.diarize.diarize_audio", return_value=turns),
    ):
        assert main() == 0
    assert transcribe.call_args.args[3] is False
    assert json.loads((tmp_path / "turns.json").read_text()) == turns
