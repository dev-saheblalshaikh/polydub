import asyncio
import json
import os
import time
from pathlib import Path
from typing import Any, Callable


async def _edge_synthesize(text: str, voice: str, pitch: int, output: Path) -> None:
    try:
        import edge_tts
    except ImportError as exc:
        raise RuntimeError("edge-tts is required for synthesis") from exc
    await edge_tts.Communicate(text, voice, pitch=f"{pitch:+d}Hz").save(str(output))


def _is_connection_error(exc: Exception) -> bool:
    retryable: list[type[BaseException]] = [ConnectionError, TimeoutError, OSError]
    try:
        import edge_tts

        edge_exceptions = getattr(edge_tts, "exceptions", None)
        for name in (
            "ConnectionClosedBeforeAudio",
            "NoAudioReceived",
            "WebSocketError",
        ):
            error_type = getattr(edge_exceptions, name, None)
            if isinstance(error_type, type):
                retryable.append(error_type)
    except ImportError:
        pass
    try:
        import aiohttp

        error_type = getattr(aiohttp, "ClientError", None)
        if isinstance(error_type, type):
            retryable.append(error_type)
    except ImportError:
        pass
    return isinstance(exc, tuple(retryable))


def synthesize_segments(
    work_dir: str | Path,
    lang: str,
    segments: list[dict[str, Any]],
    voices: dict[str, dict[str, Any]],
    synthesize: Callable[[str, str, int, Path], Any] | None = None,
) -> list[dict[str, Any]]:
    output_dir = Path(work_dir) / "tts" / lang
    output_dir.mkdir(parents=True, exist_ok=True)
    synthesize = synthesize or _edge_synthesize
    state_path = output_dir / "state.json"
    state = (
        json.loads(state_path.read_text(encoding="utf-8"))
        if state_path.is_file()
        else {}
    )
    manifest: list[dict[str, Any]] = []
    for index, segment in enumerate(segments):
        text = str(segment.get("translation") or "").strip()
        record = voices[str(segment["speaker"])]
        voice, pitch = str(record["voice"]), int(record.get("offset", 0))
        output = output_dir / f"{index:04d}.mp3"
        if not any(character.isalnum() for character in text):
            manifest.append(
                {
                    "start": segment["start"],
                    "end": segment["end"],
                    "speaker": segment["speaker"],
                    "file": None,
                    "status": "skipped",
                    "reason": "nothing speakable",
                }
            )
            state[str(index)] = {
                "text": text,
                "voice": voice,
                "pitch": pitch,
                "status": "skipped",
            }
            state_path.write_text(json.dumps(state, indent=2), encoding="utf-8")
            continue
        saved = state.get(str(index), {})
        if (
            output.is_file()
            and output.stat().st_size > 0
            and saved
            == {"text": text, "voice": voice, "pitch": pitch, "status": "done"}
        ):
            manifest.append(
                {
                    "start": segment["start"],
                    "end": segment["end"],
                    "speaker": segment["speaker"],
                    "file": str(output),
                    "status": "done",
                }
            )
            continue
        last_error: Exception | None = None
        for attempt in range(5):
            temporary = output.with_suffix(".mp3.tmp")
            if temporary.exists():
                temporary.unlink()
            try:
                result = synthesize(text, voice, pitch, temporary)
                if asyncio.iscoroutine(result):
                    asyncio.run(result)
                if not temporary.is_file() or temporary.stat().st_size == 0:
                    raise RuntimeError("synthesis produced an empty file")
                os.replace(temporary, output)
                last_error = None
                break
            except Exception as exc:
                last_error = exc
                if not _is_connection_error(exc) or attempt == 4:
                    break
                time.sleep(2 ** (attempt + 1))
        if last_error:
            raise RuntimeError(
                f"TTS failed for segment {index} ({text}): {last_error}"
            ) from last_error
        state[str(index)] = {
            "text": text,
            "voice": voice,
            "pitch": pitch,
            "status": "done",
        }
        state_path.write_text(json.dumps(state, indent=2), encoding="utf-8")
        manifest.append(
            {
                "start": segment["start"],
                "end": segment["end"],
                "speaker": segment["speaker"],
                "file": str(output),
                "status": "done",
            }
        )
        if index < len(segments) - 1:
            time.sleep(1)
    return manifest
