from pathlib import Path
from typing import Any


PIPELINE_NAME = "pyannote/speaker-diarization-community-1"


def diarize_audio(
    audio_path: str | Path,
    token: str,
    num_speakers: int | None = None,
) -> list[dict[str, Any]]:
    """Diarize audio from an in-memory waveform to avoid pyannote file decoding."""
    try:
        import soundfile as sf
        import torch
        from pyannote.audio import Pipeline
    except ImportError as exc:
        raise RuntimeError(
            "soundfile, torch, and pyannote.audio are required for diarization"
        ) from exc
    waveform, sample_rate = sf.read(str(audio_path), always_2d=True)
    waveform_tensor = torch.from_numpy(waveform.T).float()
    pipeline = Pipeline.from_pretrained(PIPELINE_NAME, token=token)
    kwargs = {"num_speakers": num_speakers} if num_speakers is not None else {}
    output = pipeline(
        {"waveform": waveform_tensor, "sample_rate": sample_rate}, **kwargs
    )
    turns: list[dict[str, Any]] = []
    for turn, _, speaker in output.exclusive_speaker_diarization.itertracks(
        yield_label=True
    ):
        turns.append(
            {
                "start": float(turn.start),
                "end": float(turn.end),
                "speaker": str(speaker),
            }
        )
    return turns
