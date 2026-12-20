import argparse
import logging
import sys
from pathlib import Path

from dubber.ingest import IngestError, download_video, extract_audio
from dubber.models import JobManifest

logging.basicConfig(level=logging.INFO, format="%(levelname)s %(message)s")
logger = logging.getLogger(__name__)


def main() -> int:
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="command", required=True)
    ingest = commands.add_parser("ingest")
    ingest.add_argument("url_or_path")
    ingest.add_argument("--out", default="work")
    args = parser.parse_args()
    try:
        video = download_video(args.url_or_path, args.out)
        audio = extract_audio(video, video.parent / "audio.wav")
        manifest = JobManifest(source=args.url_or_path, work_dir=str(video.parent), audio_path=str(audio))
        (video.parent / "manifest.json").write_text(manifest.model_dump_json(indent=2), encoding="utf-8")
        logger.info("Wrote manifest to %s", video.parent / "manifest.json")
    except IngestError as exc:
        logger.error("%s", exc)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
