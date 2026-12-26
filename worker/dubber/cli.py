import argparse
import logging
import sys
import json
import os
import time
import subprocess
from pathlib import Path

from dubber.ingest import IngestError, download_video, extract_audio
from dubber.models import JobManifest

logging.basicConfig(level=logging.INFO, format="%(levelname)s %(message)s")
logger = logging.getLogger(__name__)
_PROGRESS_RETRIES = 3
_PROGRESS_RETRY_DELAY = 0.05


def _progress(value: int, stage: str) -> None:
    path = os.getenv("POLYDUB_PROGRESS_FILE")
    if not path:
        return
    target = Path(path)
    temporary = target.with_name(f".{target.name}.tmp")
    for attempt in range(_PROGRESS_RETRIES):
        try:
            temporary.write_text(
                json.dumps({"progress": value, "stage": stage}), encoding="utf-8"
            )
            temporary.replace(target)
            return
        except PermissionError:
            if attempt + 1 == _PROGRESS_RETRIES:
                logger.warning("Could not write progress file %s; continuing", target)
                return
            time.sleep(_PROGRESS_RETRY_DELAY)
        finally:
            temporary.unlink(missing_ok=True)


def main() -> int:
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="command", required=True)
    ingest = commands.add_parser("ingest")
    ingest.add_argument("url_or_path")
    ingest.add_argument("--out", default="work")
    transcribe = commands.add_parser("transcribe")
    transcribe.add_argument("work_dir")
    transcribe.add_argument("--model", default="small")
    transcribe.add_argument("--language")
    transcribe.add_argument("--num-speakers", type=int)
    transcribe.add_argument("--no-vad", action="store_true")
    translate = commands.add_parser("translate")
    translate.add_argument("work_dir")
    translate.add_argument(
        "--lang", action="append", choices=["en", "hi", "mr"], required=True
    )
    translate.add_argument("--gender", action="append", default=[])
    tts = commands.add_parser("tts")
    tts.add_argument("work_dir")
    tts.add_argument(
        "--lang", action="append", choices=["en", "hi", "mr"], required=True
    )
    tts.add_argument("--gender", action="append", default=[])
    mix = commands.add_parser("mix")
    mix.add_argument("work_dir")
    mix.add_argument(
        "--lang", action="append", choices=["en", "hi", "mr"], required=True
    )
    dub = commands.add_parser("dub")
    dub.add_argument("url_or_path")
    dub.add_argument(
        "--lang", action="append", choices=["en", "hi", "mr"], required=True
    )
    dub.add_argument("--out", default="work")
    dub.add_argument("--model", default="small")
    dub.add_argument("--language")
    dub.add_argument("--num-speakers", type=int)
    dub.add_argument("--no-vad", action="store_true")
    dub.add_argument("--gender", action="append", default=[])
    dub.add_argument("--start", type=int)
    dub.add_argument("--end", type=int)
    args = parser.parse_args()
    try:
        if args.command == "ingest":
            video = download_video(args.url_or_path, args.out)
            audio = extract_audio(video, video.parent / "audio.wav")
            manifest = JobManifest(
                source=args.url_or_path,
                work_dir=str(video.parent),
                audio_path=str(audio),
            )
            (video.parent / "manifest.json").write_text(
                manifest.model_dump_json(indent=2), encoding="utf-8"
            )
            logger.info("Wrote manifest to %s", video.parent / "manifest.json")
        elif args.command == "transcribe":
            _transcribe(args)
        elif args.command == "translate":
            _translate(args)
        elif args.command == "tts":
            _tts(args)
        elif args.command == "mix":
            _mix(args)
        else:
            _dub(args)
    except IngestError as exc:
        logger.error(str(exc))
        return 1
    return 0


def _transcribe(args: argparse.Namespace) -> None:
    work_dir = Path(args.work_dir)
    manifest_path = work_dir / "manifest.json"
    if not manifest_path.is_file():
        raise IngestError(f"Manifest not found: {manifest_path}")
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    audio_path = Path(manifest.get("audio_path") or work_dir / "audio.wav")
    if not audio_path.is_file():
        raise IngestError(f"Audio not found: {audio_path}")
    _load_dotenv()
    token = os.getenv("HF_TOKEN")
    if not token:
        raise IngestError("HF_TOKEN is required for diarization")
    try:
        from dubber.asr import transcribe_audio
        from dubber.diarize import diarize_audio
        from dubber.merge import merge_words

        language, words = transcribe_audio(
            audio_path, args.model, args.language, not args.no_vad
        )
        turns = diarize_audio(audio_path, token, args.num_speakers)
    except Exception as exc:
        raise IngestError(f"Transcription or diarization failed: {exc}") from exc
    segments = merge_words(words, turns)
    (work_dir / "turns.json").write_text(json.dumps(turns, indent=2), encoding="utf-8")
    output = {
        "language": language,
        "segments": [segment.model_dump() for segment in segments],
    }
    (work_dir / "segments.json").write_text(
        json.dumps(output, indent=2), encoding="utf-8"
    )
    logger.info("Wrote segments to %s", work_dir / "segments.json")


def _load_dotenv() -> None:
    try:
        from dotenv import load_dotenv
    except ImportError:
        return
    load_dotenv()


def _load_dotenv_required() -> None:
    if not Path(".env").is_file():
        return
    try:
        from dotenv import load_dotenv
    except ImportError as exc:
        raise IngestError("python-dotenv is required when .env exists") from exc
    load_dotenv()


def _translate(args: argparse.Namespace) -> None:
    work_dir = Path(args.work_dir)
    input_path = work_dir / "segments.json"
    if not input_path.is_file():
        raise IngestError(f"Segments not found: {input_path}")
    _load_dotenv_required()
    if not os.getenv("GEMINI_API_KEY"):
        raise IngestError("GEMINI_API_KEY is required for translation")
    from dubber.models import Segment
    from dubber.translate import group_segments, translate_segments
    from dubber.voices import assign_voices

    data = json.loads(input_path.read_text(encoding="utf-8"))
    segments = group_segments([Segment(**item) for item in data.get("segments", [])])
    overrides = _parse_gender_overrides(args.gender)
    manifest = json.loads((work_dir / "manifest.json").read_text(encoding="utf-8"))
    audio_path = Path(manifest.get("audio_path") or work_dir / "audio.wav")
    if not audio_path.is_file():
        raise IngestError(f"Audio not found: {audio_path}")
    speakers = {segment.speaker for segment in segments}
    unknown = set(overrides) - speakers
    if unknown:
        raise IngestError(f"Unknown gender override speaker: {sorted(unknown)[0]}")
    gender_records = assign_voices(
        audio_path, [segment.model_dump() for segment in segments], "en", overrides
    )
    speaker_genders = {record["speaker"]: record["gender"] for record in gender_records}
    for language in args.lang:
        try:
            translated = translate_segments(
                segments,
                language,
                data.get("language", ""),
                speaker_genders=speaker_genders,
            )
        except Exception as exc:
            raise IngestError(f"Translation failed: {exc}") from exc
        output = {
            "language": data.get("language"),
            "target_language": language,
            "segments": [segment.model_dump() for segment in translated],
        }
        (work_dir / f"segments.{language}.json").write_text(
            json.dumps(output, ensure_ascii=False, indent=2), encoding="utf-8"
        )


def _tts(args: argparse.Namespace) -> None:
    work_dir = Path(args.work_dir)
    manifest_path = work_dir / "manifest.json"
    if not manifest_path.is_file():
        raise IngestError(f"Manifest not found: {manifest_path}")
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    audio_path = Path(manifest.get("audio_path") or work_dir / "audio.wav")
    if not audio_path.is_file():
        raise IngestError(f"Audio not found: {audio_path}")
    overrides = _parse_gender_overrides(args.gender)
    from dubber.tts import synthesize_segments
    from dubber.voices import assign_voices

    for language in args.lang:
        input_path = work_dir / f"segments.{language}.json"
        if not input_path.is_file():
            raise IngestError(f"Segments not found: {input_path}")
        data = json.loads(input_path.read_text(encoding="utf-8"))
        segments = data.get("segments", [])
        speakers = {str(segment.get("speaker")) for segment in segments}
        unknown = set(overrides) - speakers
        if unknown:
            raise IngestError(f"Unknown gender override speaker: {sorted(unknown)[0]}")
        for segment in segments:
            if not str(segment.get("translation") or "").strip():
                raise IngestError(
                    "Every segment must have non-empty translation before TTS"
                )
        records = assign_voices(audio_path, segments, language, overrides)
        voice_map = {record["speaker"]: record for record in records}
        try:
            tts_manifest = synthesize_segments(work_dir, language, segments, voice_map)
        except RuntimeError as exc:
            raise IngestError(str(exc)) from exc
        (work_dir / "tts" / language).mkdir(parents=True, exist_ok=True)
        (work_dir / "tts" / language / "voices.json").write_text(
            json.dumps(records, indent=2, allow_nan=False), encoding="utf-8"
        )
        (work_dir / "tts" / language / "manifest.json").write_text(
            json.dumps(tts_manifest, indent=2), encoding="utf-8"
        )


def _parse_gender_overrides(values: list[str]) -> dict[str, str]:
    overrides: dict[str, str] = {}
    for value in values:
        if "=" not in value:
            raise IngestError("Gender override must be SPEAKER=female or SPEAKER=male")
        speaker, gender = value.split("=", 1)
        if not speaker or gender not in {"male", "female"}:
            raise IngestError("Gender override must use male or female")
        overrides[speaker] = gender
    return overrides


def _mix(args: argparse.Namespace) -> None:
    from dubber.mix import mix_language

    for language in args.lang:
        try:
            mix_language(args.work_dir, language)
        except RuntimeError as exc:
            raise IngestError(str(exc)) from exc


def _dub(args: argparse.Namespace) -> None:
    from dubber.mix import mix_language

    languages = len(args.lang)
    _progress(5, "downloading")
    video = download_video(args.url_or_path, args.out)
    if args.start is not None or args.end is not None:
        _trim_source(video, args.start, args.end)
    audio = extract_audio(video, video.parent / "audio.wav")
    manifest = JobManifest(
        source=args.url_or_path, work_dir=str(video.parent), audio_path=str(audio)
    )
    (video.parent / "manifest.json").write_text(
        manifest.model_dump_json(indent=2), encoding="utf-8"
    )
    args.work_dir = str(video.parent)
    _progress(10, "transcribing")
    _transcribe(args)
    _progress(30, "translating")
    _translate(args)
    _progress(50, "voicing")
    _tts(args)
    _progress(70, "mixing")
    for language in args.lang:
        try:
            mix_language(video.parent, language)
        except RuntimeError as exc:
            raise IngestError(str(exc)) from exc
        _progress(70 + int(30 * (args.lang.index(language) + 1) / languages), "mixing")
    _progress(100, "done")


def _trim_source(video: Path, start: int | None, end: int | None) -> None:
    duration_result = subprocess.run(
        [
            "ffprobe",
            "-v",
            "error",
            "-show_entries",
            "format=duration",
            "-of",
            "default=noprint_wrappers=1:nokey=1",
            str(video),
        ],
        check=False,
        capture_output=True,
        text=True,
    )
    if duration_result.returncode or not duration_result.stdout.strip():
        raise IngestError("Could not determine the video length")
    duration = float(duration_result.stdout.strip())
    start_value = start or 0
    if start_value >= duration:
        raise IngestError("Start time is beyond the video length.")
    end_value = min(end if end is not None else duration, duration)
    if end_value <= start_value:
        raise IngestError("End time must be greater than start time.")
    temporary = video.with_name(".trimmed-source.mp4")
    result = subprocess.run(
        [
            "ffmpeg",
            "-y",
            "-ss",
            str(start_value),
            "-to",
            str(end_value),
            "-i",
            str(video),
            "-c:v",
            "libx264",
            "-pix_fmt",
            "yuv420p",
            "-c:a",
            "aac",
            str(temporary),
        ],
        check=False,
        capture_output=True,
        text=True,
    )
    if result.returncode:
        raise IngestError(f"ffmpeg failed to trim video: {result.stderr[-500:]}")
    temporary.replace(video)


if __name__ == "__main__":
    sys.exit(main())
