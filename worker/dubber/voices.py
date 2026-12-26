import logging
import math
from pathlib import Path
from statistics import median
from typing import Any

logger = logging.getLogger(__name__)

VOICES = {
    "en": {"male": "en-IN-PrabhatNeural", "female": "en-IN-NeerjaNeural"},
    "hi": {"male": "hi-IN-MadhurNeural", "female": "hi-IN-SwaraNeural"},
    "mr": {"male": "mr-IN-ManoharNeural", "female": "mr-IN-AarohiNeural"},
}


def estimate_pitch(
    audio_path: str | Path, segments: list[dict[str, Any]]
) -> dict[str, float | None]:
    try:
        import librosa
        import soundfile as sf
    except ImportError as exc:
        raise RuntimeError(
            "librosa and soundfile are required for voice estimation"
        ) from exc
    audio, sample_rate = sf.read(str(audio_path), always_2d=False)
    pitches: dict[str, float | None] = {}
    for speaker in {str(segment["speaker"]) for segment in segments}:
        values: list[float] = []
        for segment in segments:
            if str(segment["speaker"]) != speaker:
                continue
            start = max(0, int(float(segment["start"]) * sample_rate))
            end = min(len(audio), int(float(segment["end"]) * sample_rate))
            if end <= start:
                continue
            try:
                result = librosa.pyin(
                    audio[start:end], fmin=65, fmax=400, sr=sample_rate
                )
            except ValueError:
                continue
            values.extend(
                float(value)
                for value in result[0]
                if value is not None and math.isfinite(float(value))
            )
        pitches[speaker] = median(values) if values else None
        if not values:
            logger.warning(
                "Too little voiced audio for %s; defaulting to male (use --gender %s=male/female to override)",
                speaker,
                speaker,
            )
        elif 150 <= pitches[speaker] <= 180:
            logger.warning("Pitch for %s is in the ambiguous 150-180 Hz range", speaker)
    return pitches


def assign_voices(
    audio_path: str | Path,
    segments: list[dict[str, Any]],
    lang: str,
    overrides: dict[str, str],
) -> list[dict[str, Any]]:
    if lang not in VOICES:
        raise ValueError(f"Unsupported language: {lang}")
    speakers = sorted({str(segment["speaker"]) for segment in segments})
    pitches = estimate_pitch(audio_path, segments)
    records: list[dict[str, Any]] = []
    offsets = [0, -15, 15, -30, 30]
    gender_counts = {"male": 0, "female": 0}
    for speaker in speakers:
        pitch = pitches[speaker]
        gender = overrides.get(
            speaker, "male" if pitch is None or pitch < 165 else "female"
        )
        index = gender_counts[gender]
        gender_counts[gender] += 1
        records.append(
            {
                "speaker": speaker,
                "median_pitch": pitch,
                "gender": gender,
                "voice": VOICES[lang][gender],
                "offset": offsets[index % len(offsets)],
            }
        )
    return records
