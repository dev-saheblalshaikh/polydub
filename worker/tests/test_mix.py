import json
import shutil
import subprocess
import wave
from pathlib import Path
from unittest.mock import patch

import pytest

from dubber.mix import _assemble, _fit_clip, _trim_clip, mix_language, plan_timing


def test_plan_timing_fit_and_speedup():
    plan = plan_timing(
        [
            {"start": 0, "end": 1, "duration": 0.5},
            {"start": 1, "end": 2, "duration": 2.5},
        ],
        3,
    )
    assert plan[0]["speed"] == 0.9
    assert plan[1]["speed"] == 1.35


def test_plan_timing_cap_delays_next_and_skips():
    plan = plan_timing(
        [
            {"start": 0, "end": 1, "duration": 3},
            {"start": 1, "end": 2, "duration": 0.2, "status": "skipped"},
            {"start": 1, "end": 2, "duration": 0.5},
        ],
        4,
    )
    assert plan[0]["speed"] == 1.35
    assert plan[1]["start"] > 1


def test_delayed_clip_uses_actual_start_for_speedup():
    plan = plan_timing(
        [
            {"start": 0, "end": 1, "duration": 2},
            {"start": 0.5, "end": 1, "duration": 3},
        ],
        3,
    )
    assert plan[1]["delay"] > 0
    assert plan[1]["speed"] == 1.35


def test_short_clip_slows_toward_original_duration():
    plan = plan_timing([{"start": 0, "end": 2, "duration": 1}], 4)
    assert plan[0]["speed"] == 0.9


def test_fit_filter_has_no_stop_periods():
    with patch("dubber.mix._run") as run:
        _trim_clip(Path("input.mp3"), Path("trimmed.wav"))
    command = run.call_args.args[0]
    assert "stop_periods" not in command[command.index("-af") + 1]


def _write_wav(path: Path, frames: int) -> None:
    with wave.open(str(path), "wb") as output:
        output.setnchannels(1)
        output.setsampwidth(2)
        output.setframerate(24000)
        output.writeframes(b"\x01\x00" * frames)


def test_assemble_tiny_wavs(tmp_path: Path):
    first, second, output = tmp_path / "a.wav", tmp_path / "b.wav", tmp_path / "out.wav"
    _write_wav(first, 240)
    _write_wav(second, 240)
    _assemble(
        output, [{"path": first, "start": 0}, {"path": second, "start": 0.02}], 0.03
    )
    with wave.open(str(output), "rb") as result:
        assert result.getnframes() >= 480


def test_cli_wiring_with_mocks(tmp_path: Path, monkeypatch):
    from dubber.cli import main

    monkeypatch.setattr("sys.argv", ["dubber", "dub", "input.mp4", "--lang", "hi"])
    with (
        patch(
            "dubber.cli.download_video", return_value=tmp_path / "source.mp4"
        ) as download,
        patch("dubber.cli.extract_audio", return_value=tmp_path / "audio.wav"),
        patch("dubber.cli._transcribe"),
        patch("dubber.cli._translate"),
        patch("dubber.cli._tts"),
        patch("dubber.mix.mix_language") as mix,
    ):
        (tmp_path / "source.mp4").write_bytes(b"video")
        (tmp_path / "audio.wav").write_bytes(b"audio")
        assert main() == 0
    download.assert_called_once()
    mix.assert_called_once()


def test_cli_trim_range_before_extract(tmp_path: Path, monkeypatch):
    from dubber.cli import main

    monkeypatch.setattr(
        "sys.argv",
        ["dubber", "dub", "input.mp4", "--lang", "hi", "--start", "10", "--end", "20"],
    )
    source = tmp_path / "source.mp4"
    source.write_bytes(b"video")

    def ffmpeg(command, **kwargs):
        if command[0] == "ffmpeg":
            Path(command[-1]).write_bytes(b"trimmed")
            return type("R", (), {"returncode": 0, "stdout": "", "stderr": ""})()
        return type("R", (), {"returncode": 0, "stdout": "30", "stderr": ""})()

    with (
        patch("dubber.cli.download_video", return_value=source),
        patch("dubber.cli.subprocess.run", side_effect=ffmpeg) as run,
        patch("dubber.cli.extract_audio", return_value=tmp_path / "audio.wav"),
        patch("dubber.cli._transcribe"),
        patch("dubber.cli._translate"),
        patch("dubber.cli._tts"),
        patch("dubber.mix.mix_language"),
    ):
        (tmp_path / "audio.wav").write_bytes(b"audio")
        assert main() == 0
    assert run.call_args_list[0].args[0][0] == "ffprobe"
    assert run.call_args_list[1].args[0][0] == "ffmpeg"


def test_mix_language_accepts_tts_manifest_format(tmp_path: Path):
    work = tmp_path
    source = work / "source.mp4"
    source.write_bytes(b"video")
    tts_dir = work / "tts" / "hi"
    tts_dir.mkdir(parents=True)
    clip = tts_dir / "0000.mp3"
    clip.write_bytes(b"mp3")
    (tts_dir / "manifest.json").write_text(
        json.dumps(
            [
                {
                    "start": 0,
                    "end": 1,
                    "speaker": "A",
                    "file": str(clip),
                    "status": "done",
                },
                {
                    "start": 1,
                    "end": 2,
                    "speaker": "A",
                    "file": None,
                    "status": "skipped",
                    "reason": "nothing speakable",
                },
            ]
        )
    )
    fitted = work / "tts" / "hi" / "fitted" / "0000.wav"

    def fake_trim(_source, output):
        _write_wav(output, 240)

    with (
        patch("dubber.mix._probe_duration", return_value=10.0),
        patch("dubber.mix._trim_clip", side_effect=fake_trim),
        patch(
            "dubber.mix._fit_clip",
            side_effect=lambda _source, output, _speed: _write_wav(output, 240),
        ),
        patch("dubber.mix._run"),
    ):
        result = mix_language(work, "hi")
    assert result == work / "output.hi.mp4"
    assert fitted.is_file()


@pytest.mark.integration
def test_trim_keeps_both_tones(tmp_path: Path):
    ffmpeg = shutil.which("ffmpeg")
    if not ffmpeg:
        pytest.skip("ffmpeg is not installed")
    source = tmp_path / "input.wav"
    trimmed = tmp_path / "trimmed.wav"
    subprocess.run(
        [
            ffmpeg,
            "-y",
            "-f",
            "lavfi",
            "-i",
            "sine=frequency=440:duration=0.5",
            "-f",
            "lavfi",
            "-i",
            "anullsrc=r=24000:cl=mono:d=0.5",
            "-f",
            "lavfi",
            "-i",
            "sine=frequency=880:duration=0.5",
            "-filter_complex",
            "[0:a][1:a][2:a]concat=n=3:v=0:a=1[a]",
            "-map",
            "[a]",
            str(source),
        ],
        check=True,
        capture_output=True,
    )
    with patch(
        "dubber.mix._run",
        wraps=lambda command: subprocess.run(
            command, check=True, capture_output=True, text=True
        ),
    ):
        _trim_clip(source, trimmed)
    with wave.open(str(trimmed), "rb") as output:
        duration = output.getnframes() / output.getframerate()
    assert 1.3 < duration < 1.6
