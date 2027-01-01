import shutil
import subprocess

import numpy as np
import pytest
import soundfile as sf

from app.audio_engine import (
    AudioDecodeError,
    AudioEngine,
    ClipBoundaryError,
    load_audio_file,
)


def _write_test_audio(path, sample_rate=8000, duration=8.0, channels=2):
    frame_count = round(sample_rate * duration)
    time = np.arange(frame_count, dtype=np.float32) / sample_rate
    mono = 0.2 * np.sin(2 * np.pi * 330 * time)
    audio = np.stack(
        [mono, 0.7 * mono + 0.03 * np.sin(2 * np.pi * 90 * time)][:channels],
        axis=1,
    )
    sf.write(path, audio, sample_rate, subtype="PCM_16")
    return audio, sample_rate


def _encode_test_format(path, audio, sample_rate, codec, container_format):
    ffmpeg = shutil.which("ffmpeg")
    if ffmpeg is None:
        pytest.skip(f"FFmpeg is unavailable; cannot encode {codec} fixture")
    source_path = path.with_name("source.wav")
    sf.write(source_path, audio, sample_rate, subtype="PCM_16")
    encoder_args = {
        "libmp3lame": ["-c:a", "libmp3lame"],
        "aac-adts": ["-c:a", "aac", "-f", "adts"],
        "aac-m4a": ["-c:a", "aac"],
    }[codec]
    try:
        subprocess.run(
            [
                ffmpeg,
                "-nostdin",
                "-y",
                "-i",
                str(source_path),
                "-ar",
                str(sample_rate),
                "-ac",
                "2",
                *encoder_args,
                "-f",
                container_format,
                str(path),
            ],
            check=True,
            capture_output=True,
            text=True,
        )
    except subprocess.CalledProcessError as exc:
        pytest.skip(f"Installed FFmpeg cannot encode {codec}: {exc.stderr[-500:]}")


def test_load_audio_preserves_mono_stereo_and_original_sample_rate(tmp_path):
    stereo_path = tmp_path / "stereo.wav"
    stereo, sample_rate = _write_test_audio(stereo_path, duration=2.0)
    decoded, decoded_rate = load_audio_file(stereo_path, mono=False)

    assert decoded_rate == sample_rate
    assert decoded.shape == (2, stereo.shape[0])
    np.testing.assert_allclose(decoded.T, stereo, atol=4e-5)

    mono_path = tmp_path / "mono.wav"
    _write_test_audio(mono_path, channels=1, duration=2.0)
    mono, _ = load_audio_file(mono_path, mono=False)
    assert mono.shape == (1, sample_rate * 2)


@pytest.mark.parametrize(
    ("suffix", "codec", "container_format"),
    [
        (".mp3", "libmp3lame", "mp3"),
        (".aac", "aac-adts", "adts"),
        (".m4a", "aac-m4a", "ipod"),
    ],
)
def test_load_supported_compressed_audio_formats(
    tmp_path,
    suffix,
    codec,
    container_format,
):
    source_path = tmp_path / "source.wav"
    audio, sample_rate = _write_test_audio(source_path, duration=1.0)
    encoded_path = tmp_path / f"encoded{suffix}"
    _encode_test_format(encoded_path, audio, sample_rate, codec, container_format)

    decoded, decoded_rate = load_audio_file(encoded_path, mono=False)
    assert decoded_rate == sample_rate
    assert decoded.shape[0] == 2
    assert decoded.shape[1] > sample_rate * 0.9
    assert np.isfinite(decoded).all()


def test_extract_samples_is_exact_for_mono_and_stereo_and_rejects_bad_bounds():
    engine = AudioEngine()
    source = np.arange(2 * 8000, dtype=np.float32).reshape(2, 8000)
    clipped = engine._extract_samples(source, 8000, 0.25, 0.5)
    np.testing.assert_array_equal(clipped, source[:, 2000:6000])

    mono = source[:1]
    np.testing.assert_array_equal(
        engine._extract_samples(mono, 8000, 0.0, 0.25),
        mono[:, :2000],
    )
    np.testing.assert_array_equal(
        engine._extract_samples(source, 8000, 0.5, 0.5),
        source[:, 4000:8000],
    )
    with pytest.raises(ClipBoundaryError):
        engine._extract_samples(source, 8000, -0.01, 0.5)
    with pytest.raises(ClipBoundaryError):
        engine._extract_samples(source, 8000, 1.5, 0.6)
    with pytest.raises(ClipBoundaryError):
        engine._extract_samples(source, 8000, float("nan"), 0.5)


def test_clip_and_reverse_writes_exact_eight_second_stereo_wav(tmp_path):
    input_path = tmp_path / "input.wav"
    output_path = tmp_path / "reversed.wav"
    original, sample_rate = _write_test_audio(input_path, sample_rate=8000, duration=10.0)

    AudioEngine().clip_and_reverse(input_path, output_path, start_sec=1.0, duration_sec=8.0)
    result, result_rate = sf.read(output_path, dtype="float32", always_2d=True)

    expected = original[sample_rate : 9 * sample_rate][::-1]
    peak = np.max(np.abs(expected))
    expected = expected * (10 ** (-3 / 20) / peak)
    assert result_rate == sample_rate
    assert result.shape == (8 * sample_rate, 2)
    np.testing.assert_allclose(result, expected, atol=2e-4)


def test_reverse_preserves_mono_and_reverses_time_only(tmp_path):
    input_path = tmp_path / "input.wav"
    output_path = tmp_path / "reverse.wav"
    source, sample_rate = _write_test_audio(input_path, sample_rate=8000, duration=2.0, channels=1)

    AudioEngine().simple_reverse(input_path, output_path)
    result, result_rate = sf.read(output_path, dtype="float32", always_2d=True)
    expected = source[::-1]
    expected *= 10 ** (-3 / 20) / np.max(np.abs(expected))

    assert result_rate == sample_rate
    assert result.shape == source.shape
    np.testing.assert_allclose(result, expected, atol=2e-4)


def test_empty_corrupt_and_very_short_audio_fail_explicitly(tmp_path):
    empty = tmp_path / "empty.wav"
    empty.write_bytes(b"")
    corrupt = tmp_path / "corrupt.wav"
    corrupt.write_bytes(b"not a wav file")

    for path in (empty, corrupt):
        with pytest.raises(AudioDecodeError):
            load_audio_file(path)

    short_path = tmp_path / "short.wav"
    _write_test_audio(short_path, duration=0.1)
    result = AudioEngine().analyze_and_find_best_clip(str(short_path), "short")
    assert not result.analysis_successful
    assert result.best_clip is None


def test_heuristic_scores_are_not_reported_as_confidence(tmp_path):
    audio_path = tmp_path / "long.wav"
    _write_test_audio(audio_path, sample_rate=22050, duration=30.0, channels=1)

    result = AudioEngine().analyze_and_find_best_clip(str(audio_path), "heuristic")
    assert not result.analysis_successful
    assert "manual" in result.message.lower()
    if result.best_clip is not None:
        assert result.best_clip.confidence == 0.0
        assert result.best_clip.end_sec - result.best_clip.start_sec == pytest.approx(8.0)
