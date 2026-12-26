import json
import logging
import shutil
import subprocess
import wave
from pathlib import Path
from typing import Any

logger = logging.getLogger(__name__)


def plan_timing(
    entries: list[dict[str, Any]], video_duration: float
) -> list[dict[str, Any]]:
    """Plan non-overlapping clip starts and atempo values without touching files."""
    spoken = [entry for entry in entries if entry.get("status") != "skipped"]
    planned: list[dict[str, Any]] = []
    next_start = 0.0
    for index, entry in enumerate(spoken):
        original_start = float(entry["start"])
        start = max(original_start, next_start)
        slot_end = (
            float(spoken[index + 1]["start"])
            if index + 1 < len(spoken)
            else video_duration
        )
        slot = slot_end - start
        duration = float(entry.get("duration", entry["end"] - entry["start"]))
        original_duration = max(0.0, float(entry["end"]) - float(entry["start"]))
        target_speed = (
            max(0.9, duration / original_duration) if original_duration > 0 else 1.0
        )
        required_speed = duration / slot if slot > 0 else 1.35
        speed = min(1.35, max(target_speed, required_speed, 0.9))
        fitted_duration = duration / speed
        end = start + fitted_duration
        delay = max(0.0, start - original_start)
        planned.append(
            {"entry": entry, "start": start, "end": end, "speed": speed, "delay": delay}
        )
        next_start = end
    return planned


def _run(command: list[str]) -> None:
    try:
        subprocess.run(command, check=True, capture_output=True, text=True)
    except (OSError, subprocess.CalledProcessError) as exc:
        raise RuntimeError(f"ffmpeg command failed: {exc}") from exc


def _probe_duration(path: Path) -> float:
    ffprobe = shutil.which("ffprobe")
    if not ffprobe:
        raise RuntimeError("ffprobe is required for mixing")
    try:
        result = subprocess.run(
            [
                ffprobe,
                "-v",
                "error",
                "-show_entries",
                "format=duration",
                "-of",
                "default=noprint_wrappers=1:nokey=1",
                str(path),
            ],
            check=True,
            capture_output=True,
            text=True,
        )
        return float(result.stdout.strip())
    except (OSError, ValueError, subprocess.CalledProcessError) as exc:
        raise RuntimeError(f"Could not read duration for {path}: {exc}") from exc


def _wav_duration(path: Path) -> float:
    with wave.open(str(path), "rb") as source:
        return source.getnframes() / source.getframerate()


def _trim_clip(source: Path, output: Path) -> None:
    trim = "silenceremove=start_periods=1:start_duration=0.05:start_threshold=-45dB"
    filters = f"{trim},areverse,{trim},areverse"
    _run(
        [
            shutil.which("ffmpeg") or "ffmpeg",
            "-y",
            "-i",
            str(source),
            "-af",
            filters,
            "-ac",
            "1",
            "-ar",
            "24000",
            "-sample_fmt",
            "s16",
            str(output),
        ]
    )


def _fit_clip(source: Path, output: Path, speed: float) -> None:
    filters: list[str] = []
    if speed > 1.0:
        filters.append(f"atempo={speed:.8f}")
    command = [shutil.which("ffmpeg") or "ffmpeg", "-y", "-i", str(source)]
    if filters:
        command.extend(["-af", ",".join(filters)])
    command.extend(["-ac", "1", "-ar", "24000", "-sample_fmt", "s16", str(output)])
    _run(command)


def _assemble(output: Path, clips: list[dict[str, Any]], duration: float) -> None:
    output.parent.mkdir(parents=True, exist_ok=True)
    with wave.open(str(output), "wb") as target:
        target.setnchannels(1)
        target.setsampwidth(2)
        target.setframerate(24000)
        cursor = 0.0
        for clip in clips:
            start = float(clip["start"])
            silence = max(0.0, start - cursor)
            target.writeframes(b"\0\0" * round(silence * 24000))
            with wave.open(str(clip["path"]), "rb") as source:
                target.writeframes(source.readframes(source.getnframes()))
            cursor = start + _wav_duration(Path(clip["path"]))
        if duration > cursor:
            target.writeframes(b"\0\0" * round((duration - cursor) * 24000))


def mix_language(work_dir: str | Path, lang: str) -> Path:
    work = Path(work_dir)
    manifest_path = work / "tts" / lang / "manifest.json"
    source_video = work / "source.mp4"
    if not manifest_path.is_file():
        raise RuntimeError(f"TTS manifest not found: {manifest_path}")
    if not source_video.is_file():
        raise RuntimeError(f"Source video not found: {source_video}")
    entries = json.loads(manifest_path.read_text(encoding="utf-8"))
    video_duration = _probe_duration(source_video)
    trimmed_dir = work / "tts" / lang / "trimmed"
    fitted_dir = work / "tts" / lang / "fitted"
    trimmed_dir.mkdir(parents=True, exist_ok=True)
    fitted_dir.mkdir(parents=True, exist_ok=True)
    raw: list[dict[str, Any]] = []
    for index, entry in enumerate(entries):
        if entry.get("status") == "skipped":
            continue
        path = Path(entry["file"])
        trimmed = trimmed_dir / f"{index:04d}.wav"
        _trim_clip(path, trimmed)
        raw.append(
            {
                **entry,
                "duration": _wav_duration(trimmed),
                "index": index,
                "trimmed": trimmed,
            }
        )
    plan = plan_timing(raw, video_duration)
    clips: list[dict[str, Any]] = []
    for item in plan:
        entry = item["entry"]
        fitted = fitted_dir / f"{entry['index']:04d}.wav"
        _fit_clip(Path(entry["trimmed"]), fitted, item["speed"])
        item["path"] = fitted
        if item["delay"] > 0:
            logger.warning(
                "Delayed clip %s by %.3f seconds to avoid overlap",
                entry["index"],
                item["delay"],
            )
        clips.append(item)
    dub = work / f"dub.{lang}.wav"
    _assemble(
        dub, clips, max(video_duration, plan[-1]["end"] if plan else video_duration)
    )
    if plan and plan[-1]["end"] > video_duration:
        logger.warning(
            "Dub audio is longer than the source video by %.3f seconds",
            plan[-1]["end"] - video_duration,
        )
    output = work / f"output.{lang}.mp4"
    _run(
        [
            shutil.which("ffmpeg") or "ffmpeg",
            "-y",
            "-i",
            str(source_video),
            "-i",
            str(dub),
            "-map",
            "0:v:0",
            "-map",
            "1:a:0",
            "-c:v",
            "copy",
            "-c:a",
            "aac",
            str(output),
        ]
    )
    return output
