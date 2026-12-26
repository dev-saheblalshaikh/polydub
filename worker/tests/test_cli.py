import json
from pathlib import Path
from unittest.mock import patch

from dubber.cli import main


def test_manifest_written(tmp_path: Path, monkeypatch) -> None:
    video = tmp_path / "work" / "video" / "source.mp4"
    audio = video.parent / "audio.wav"
    video.parent.mkdir(parents=True)
    video.write_bytes(b"video")
    monkeypatch.setattr(
        "sys.argv", ["dubber", "ingest", "input.mp4", "--out", str(tmp_path / "work")]
    )
    with (
        patch("dubber.cli.download_video", return_value=video),
        patch("dubber.cli.extract_audio", return_value=audio),
    ):
        assert main() == 0
    manifest = json.loads((video.parent / "manifest.json").read_text())
    assert manifest["audio_path"] == str(audio)
