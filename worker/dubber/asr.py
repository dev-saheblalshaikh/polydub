from pathlib import Path
from typing import Any


def transcribe_audio(
    audio_path: str | Path,
    model_name: str = "small",
    language: str | None = None,
    vad_filter: bool = True,
) -> tuple[str, list[dict[str, Any]]]:
    """Transcribe audio and return detected language plus word timings."""
    try:
        from faster_whisper import WhisperModel
    except ImportError as exc:
        raise RuntimeError("faster-whisper is required for transcription") from exc
    model = WhisperModel(model_name, device="cpu", compute_type="int8")
    segments, info = model.transcribe(
        str(audio_path), language=language, word_timestamps=True, vad_filter=vad_filter
    )
    words: list[dict[str, Any]] = []
    for segment in segments:
        for word in segment.words or []:
            words.append(
                {"start": float(word.start), "end": float(word.end), "text": word.word}
            )
    return str(info.language), words
