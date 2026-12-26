import shutil
import subprocess
import logging
import hashlib
from pathlib import Path
from urllib.parse import urlparse

logger = logging.getLogger(__name__)


class IngestError(RuntimeError):
    """Raised when video or audio ingestion fails."""


def _is_url(value: str) -> bool:
    return bool(urlparse(value).scheme and urlparse(value).netloc)


def download_video(url_or_path: str, out_dir: str | Path) -> Path:
    destination = Path(out_dir)
    if not _is_url(url_or_path):
        source = Path(url_or_path)
        if not source.is_file():
            raise IngestError(f"Local video not found: {source}")
        resolved_source = source.resolve()
        path_hash = hashlib.sha256(str(resolved_source).encode("utf-8")).hexdigest()[:8]
        target_dir = destination / f"{source.stem}-{path_hash}"
        target_dir.mkdir(parents=True, exist_ok=True)
        target = target_dir / "source.mp4"
        try:
            if not target.exists() or not target.samefile(source):
                shutil.copyfile(source, target)
        except OSError as exc:
            raise IngestError(f"Failed to copy local video: {exc}") from exc
        return target
    if not shutil.which("ffmpeg"):
        raise IngestError("ffmpeg is required to download and merge video streams")
    if not shutil.which("deno"):
        logger.warning(
            "Deno was not found on PATH; yt-dlp JavaScript challenges may fail"
        )
    try:
        import yt_dlp
    except ImportError as exc:
        raise IngestError("yt-dlp is required to download a URL") from exc
    destination.mkdir(parents=True, exist_ok=True)
    options = {
        "format": "bv*[height<=1080]+ba/b",
        "noplaylist": True,
        "outtmpl": str(destination / "%(id)s" / "source.%(ext)s"),
        "merge_output_format": "mp4",
        "js_runtimes": {"deno": {}},
        "remote_components": ["ejs:github"],
    }
    try:
        with yt_dlp.YoutubeDL(options) as downloader:
            info = downloader.extract_info(url_or_path, download=True)
            video_id = info.get("id")
    except Exception as exc:
        raise IngestError(f"yt-dlp failed to download video: {exc}") from exc
    if not video_id:
        raise IngestError("yt-dlp did not return a video ID")
    target = destination / video_id / "source.mp4"
    if not target.is_file():
        raise IngestError(f"yt-dlp did not create expected file: {target}")
    return target


def extract_audio(video_path: str | Path, out_wav: str | Path) -> Path:
    ffmpeg = shutil.which("ffmpeg")
    if not ffmpeg:
        raise IngestError("ffmpeg is required but was not found on PATH")
    output = Path(out_wav)
    output.parent.mkdir(parents=True, exist_ok=True)
    command = [
        ffmpeg,
        "-y",
        "-i",
        str(video_path),
        "-vn",
        "-ar",
        "16000",
        "-ac",
        "1",
        str(output),
    ]
    try:
        subprocess.run(command, check=True, capture_output=True, text=True)
    except subprocess.CalledProcessError as exc:
        stderr = (exc.stderr or "")[-500:]
        raise IngestError(
            f"ffmpeg failed to extract audio: {exc}; stderr: {stderr}"
        ) from exc
    except OSError as exc:
        raise IngestError(f"ffmpeg failed to extract audio: {exc}") from exc
    return output
