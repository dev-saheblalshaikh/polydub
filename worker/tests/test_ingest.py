import subprocess
import sys
import types
from pathlib import Path
from unittest.mock import patch

import pytest

from dubber.ingest import IngestError, download_video, extract_audio


def test_local_path_input(tmp_path: Path) -> None:
    source = tmp_path / "interview.mov"
    source.write_bytes(b"video")
    result = download_video(str(source), tmp_path / "work")
    assert result == tmp_path / "work" / "interview" / "source.mp4"
    assert result.read_bytes() == b"video"


def test_missing_ffmpeg(tmp_path: Path) -> None:
    with patch("dubber.ingest.shutil.which", return_value=None):
        with pytest.raises(IngestError, match="ffmpeg"):
            extract_audio(tmp_path / "source.mp4", tmp_path / "audio.wav")


def test_ffmpeg_failure(tmp_path: Path) -> None:
    with patch("dubber.ingest.shutil.which", return_value="ffmpeg"), patch(
        "dubber.ingest.subprocess.run", side_effect=subprocess.CalledProcessError(1, ["ffmpeg"])
    ):
        with pytest.raises(IngestError, match="ffmpeg failed"):
            extract_audio(tmp_path / "source.mp4", tmp_path / "audio.wav")


def test_url_download_passes_stream_and_js_options(tmp_path: Path) -> None:
    video_dir = tmp_path / "work" / "video-id"
    video_dir.mkdir(parents=True)
    expected = video_dir / "source.mp4"
    expected.write_bytes(b"video")

    class FakeDownloader:
        options = None

        def __init__(self, options):
            FakeDownloader.options = options

        def __enter__(self):
            return self

        def __exit__(self, *args):
            return False

        def extract_info(self, url, download):
            assert download is True
            return {"id": "video-id"}

    fake_yt_dlp = types.SimpleNamespace(YoutubeDL=FakeDownloader)
    with patch.dict(sys.modules, {"yt_dlp": fake_yt_dlp}), patch(
        "dubber.ingest.shutil.which", side_effect=lambda name: "tool" if name == "ffmpeg" else None
    ):
        assert download_video("https://youtu.be/video-id", tmp_path / "work") == expected
    assert FakeDownloader.options["format"] == "bv*[height<=1080]+ba/b"
    assert FakeDownloader.options["merge_output_format"] == "mp4"
    assert FakeDownloader.options["js_runtimes"] == {"deno": {}}
    assert FakeDownloader.options["remote_components"] == ["ejs:github"]
    assert FakeDownloader.options["noplaylist"] is True


def test_url_download_missing_ffmpeg(tmp_path: Path) -> None:
    with patch("dubber.ingest.shutil.which", return_value=None):
        with pytest.raises(IngestError, match="ffmpeg"):
            download_video("https://youtu.be/video-id", tmp_path / "work")
