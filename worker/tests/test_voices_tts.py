from pathlib import Path
import json
import types
from unittest.mock import patch

from dubber.tts import synthesize_segments
from dubber.voices import assign_voices, estimate_pitch


def test_assign_voices_uses_pitch_and_override():
    segments = [
        {"start": 0, "end": 1, "speaker": "A"},
        {"start": 1, "end": 2, "speaker": "B"},
    ]
    with patch("dubber.voices.estimate_pitch", return_value={"A": 120.0, "B": 210.0}):
        records = assign_voices("audio.wav", segments, "hi", {"A": "female"})
    assert records[0]["gender"] == "female"
    assert records[0]["voice"] == "hi-IN-SwaraNeural"
    assert records[1]["gender"] == "female"
    assert records[0]["offset"] == 0
    assert records[1]["offset"] == -15


def test_tts_retries_fake_synthesis(tmp_path: Path):
    calls = []

    def fake_synthesize(text, voice, pitch, output):
        calls.append(output)
        if len(calls) < 3:
            raise ConnectionError("temporary network error")
        output.write_bytes(b"mp3")

    segments = [{"start": 0, "end": 1, "speaker": "A", "translation": "Namaste"}]
    with patch("dubber.tts.time.sleep") as sleep:
        manifest = synthesize_segments(
            tmp_path,
            "hi",
            segments,
            {"A": {"voice": "voice", "offset": 15}},
            fake_synthesize,
        )
    assert len(calls) == 3
    assert all(call.suffix == ".tmp" for call in calls)
    assert manifest[0]["file"].endswith("0000.mp3")
    assert Path(manifest[0]["file"]).read_bytes() == b"mp3"
    assert [call.args[0] for call in sleep.call_args_list] == [2, 4]


def test_tts_retries_edge_and_aiohttp_connection_errors(tmp_path: Path):
    class ConnectionClosedBeforeAudio(Exception):
        pass

    class NoAudioReceived(Exception):
        pass

    class WebSocketError(Exception):
        pass

    fake_edge_tts = types.SimpleNamespace(
        exceptions=types.SimpleNamespace(
            ConnectionClosedBeforeAudio=ConnectionClosedBeforeAudio,
            NoAudioReceived=NoAudioReceived,
            WebSocketError=WebSocketError,
        )
    )
    fake_aiohttp = types.SimpleNamespace(ClientError=Exception)
    calls = []

    def fake_synthesize(text, voice, pitch, output):
        calls.append(1)
        if len(calls) == 1:
            raise ConnectionClosedBeforeAudio("closed before audio")
        output.write_bytes(b"mp3")

    segments = [{"start": 0, "end": 1, "speaker": "A", "translation": "Hello"}]
    with (
        patch.dict("sys.modules", {"edge_tts": fake_edge_tts, "aiohttp": fake_aiohttp}),
        patch("dubber.tts.time.sleep") as sleep,
    ):
        synthesize_segments(
            tmp_path, "hi", segments, {"A": {"voice": "voice"}}, fake_synthesize
        )
    assert len(calls) == 2
    assert sleep.call_args.args[0] == 2


def test_tts_passes_pitch_and_resumes(tmp_path: Path):
    calls = []

    def fake_synthesize(text, voice, pitch, output):
        calls.append((text, voice, pitch))
        output.write_bytes(b"mp3")

    segments = [{"start": 0, "end": 1, "speaker": "A", "translation": "Hello"}]
    voices = {"A": {"voice": "voice", "offset": -15}}
    with patch("dubber.tts.time.sleep"):
        synthesize_segments(tmp_path, "hi", segments, voices, fake_synthesize)
        synthesize_segments(tmp_path, "hi", segments, voices, fake_synthesize)
    assert calls == [("Hello", "voice", -15)]


def test_tts_records_nothing_speakable(tmp_path: Path):
    segments = [{"start": 0, "end": 1, "speaker": "A", "translation": "..."}]
    manifest = synthesize_segments(
        tmp_path, "hi", segments, {"A": {"voice": "voice"}}, lambda *args: None
    )
    assert manifest[0]["status"] == "skipped"
    assert manifest[0]["reason"] == "nothing speakable"


def test_all_nan_pitch_defaults_to_male_and_null(tmp_path: Path, caplog):
    fake_sf = types.SimpleNamespace(read=lambda *args, **kwargs: ([0.0] * 100, 100))
    fake_librosa = types.SimpleNamespace(
        pyin=lambda *args, **kwargs: ([float("nan"), None], None, None)
    )
    with patch.dict("sys.modules", {"soundfile": fake_sf, "librosa": fake_librosa}):
        records = assign_voices(
            tmp_path / "audio.wav",
            [{"start": 0, "end": 1, "speaker": "SPEAKER_01"}],
            "mr",
            {},
        )
    assert records[0]["median_pitch"] is None
    assert records[0]["gender"] == "male"
    assert "SPEAKER_01" in caplog.text
    assert "--gender SPEAKER_01=male/female" in caplog.text


def test_short_audio_has_no_pitch(tmp_path: Path, caplog):
    fake_sf = types.SimpleNamespace(read=lambda *args, **kwargs: ([0.0], 16000))
    fake_librosa = types.SimpleNamespace(
        pyin=lambda *args, **kwargs: (_ for _ in ()).throw(ValueError("too short"))
    )
    with patch.dict("sys.modules", {"soundfile": fake_sf, "librosa": fake_librosa}):
        result = estimate_pitch(
            tmp_path / "audio.wav", [{"start": 0, "end": 1, "speaker": "SPEAKER_01"}]
        )
    assert result == {"SPEAKER_01": None}
    assert "SPEAKER_01" in caplog.text


def test_tts_cli_writes_voices_per_language(tmp_path: Path, monkeypatch):
    (tmp_path / "manifest.json").write_text(
        json.dumps({"audio_path": str(tmp_path / "audio.wav")})
    )
    (tmp_path / "audio.wav").write_bytes(b"audio")
    for language in ("hi", "mr"):
        (tmp_path / f"segments.{language}.json").write_text(
            json.dumps(
                {
                    "segments": [
                        {"start": 0, "end": 1, "speaker": "A", "translation": "Hello"}
                    ]
                }
            )
        )
    monkeypatch.setattr(
        "sys.argv", ["dubber", "tts", str(tmp_path), "--lang", "hi", "--lang", "mr"]
    )
    with (
        patch(
            "dubber.voices.assign_voices",
            return_value=[
                {
                    "speaker": "A",
                    "median_pitch": None,
                    "gender": "male",
                    "voice": "v",
                    "offset": 0,
                }
            ],
        ),
        patch("dubber.tts.synthesize_segments", return_value=[]),
    ):
        from dubber.cli import main

        assert main() == 0
    assert (tmp_path / "tts" / "hi" / "voices.json").is_file()
    assert (tmp_path / "tts" / "mr" / "voices.json").is_file()
    assert not (tmp_path / "voices.json").exists()
