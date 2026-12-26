import json
from pathlib import Path
from unittest.mock import patch

from dubber.cli import main


def test_translate_cli_writes_utf8_outputs(tmp_path: Path, monkeypatch):
    (tmp_path / "segments.json").write_text(
        json.dumps({"language": "en", "segments": []})
    )
    (tmp_path / "manifest.json").write_text(
        json.dumps({"audio_path": str(tmp_path / "audio.wav")})
    )
    (tmp_path / "audio.wav").write_bytes(b"audio")
    monkeypatch.setenv("GEMINI_API_KEY", "secret")
    monkeypatch.setattr(
        "sys.argv",
        ["dubber", "translate", str(tmp_path), "--lang", "hi", "--lang", "mr"],
    )
    with (
        patch("dubber.cli._load_dotenv_required"),
        patch("dubber.voices.assign_voices", return_value=[]),
        patch("dubber.translate.translate_segments", return_value=[]),
    ):
        assert main() == 0
    assert (tmp_path / "segments.hi.json").is_file()
    assert (tmp_path / "segments.mr.json").is_file()
