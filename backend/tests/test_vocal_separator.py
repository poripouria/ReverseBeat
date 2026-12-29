import hashlib
import os
import threading

import numpy as np
import pytest
import soundfile as sf

from app.vocal_separator import (
    MODEL_FILENAME,
    MODEL_FRAMES,
    MODEL_FREQ_BINS,
    SeparationCancelledError,
    SeparationConfig,
    VocalModelIntegrityError,
    VocalModelUnavailableError,
    VocalSeparator,
)


class _TensorInfo:
    def __init__(self, name, shape):
        self.name = name
        self.shape = shape
        self.type = "tensor(float)"


class _FakeSession:
    def get_inputs(self):
        return [_TensorInfo("mix_spec", [1, 4, MODEL_FREQ_BINS, MODEL_FRAMES])]

    def get_outputs(self):
        return [_TensorInfo("stems_spec", [1, 16, MODEL_FREQ_BINS, MODEL_FRAMES])]


def test_missing_model_asset_fails_explicitly(tmp_path):
    separator = VocalSeparator(model_path=tmp_path / MODEL_FILENAME)
    with pytest.raises(VocalModelUnavailableError, match="SCNET_MODEL_PATH"):
        separator._get_session()


def test_model_integrity_is_checked_before_session_initialization(tmp_path, monkeypatch):
    import onnxruntime

    model_path = tmp_path / MODEL_FILENAME
    model_path.write_bytes(b"not a valid model")
    monkeypatch.setattr(
        onnxruntime,
        "InferenceSession",
        lambda *args, **kwargs: pytest.fail("session initialized before digest check"),
    )
    separator = VocalSeparator(model_path, expected_sha256="0" * 64)

    with pytest.raises(VocalModelIntegrityError, match="SHA-256 mismatch"):
        separator._get_session()


def test_loaded_model_session_is_reused(tmp_path, monkeypatch):
    import onnxruntime

    model_path = tmp_path / MODEL_FILENAME
    model_path.write_bytes(b"test model asset")
    digest = hashlib.sha256(model_path.read_bytes()).hexdigest()
    calls = []
    monkeypatch.setattr(
        onnxruntime,
        "InferenceSession",
        lambda *args, **kwargs: calls.append(_FakeSession()) or calls[-1],
    )
    separator = VocalSeparator(model_path, expected_sha256=digest)

    first = separator._get_session()
    second = separator._get_session()
    assert first is second
    assert len(calls) == 1


def test_resampling_preserves_channel_alignment_and_requested_length():
    sample_rate = 48000
    sample_count = 48001
    stereo = np.stack(
        [
            np.sin(np.arange(sample_count, dtype=np.float32) / 15),
            np.cos(np.arange(sample_count, dtype=np.float32) / 17),
        ]
    )

    at_model_rate = VocalSeparator._resample(stereo, sample_rate, 44100)
    restored = VocalSeparator._resample(at_model_rate, 44100, sample_rate)
    restored = VocalSeparator._fit_length(restored, sample_count)

    assert at_model_rate.shape == (2, round(sample_count * 44100 / sample_rate))
    assert restored.shape == stereo.shape
    assert np.isfinite(restored).all()


def test_cancelled_separation_stops_before_processing_chunks():
    cancelled = threading.Event()
    cancelled.set()
    separator = VocalSeparator(model_path="unused")

    with pytest.raises(SeparationCancelledError):
        separator._separate_chunks(
            session=None,
            audio=np.zeros((2, 100), dtype=np.float32),
            config=SeparationConfig(cancel_event=cancelled),
        )


def test_scnet_smoke_with_real_cpu_inference(tmp_path, record_property):
    configured_model = os.getenv("SCNET_MODEL_PATH")
    if not configured_model:
        pytest.skip("Set SCNET_MODEL_PATH to run real SCNet inference")

    import psutil
    import time

    sample_rate = 44100
    duration = 13.0
    time_axis = np.arange(round(sample_rate * duration), dtype=np.float32) / sample_rate
    fundamental = (
        145
        + 22 * np.sin(2 * np.pi * 0.31 * time_axis)
        + 5 * np.sin(2 * np.pi * 4.8 * time_axis)
    )
    phase = 2 * np.pi * np.cumsum(fundamental) / sample_rate
    clean_voice = np.zeros_like(time_axis)
    for harmonic in range(1, 45):
        frequency = harmonic * fundamental
        formants = sum(
            np.exp(-0.5 * ((frequency - center) / width) ** 2)
            for center, width in ((650, 150), (1150, 200), (2500, 350))
        )
        clean_voice += (formants / harmonic) * np.sin(harmonic * phase)
    clean_voice /= np.max(np.abs(clean_voice))
    syllables = 0.2 + 0.8 * (
        0.5 + 0.5 * np.sin(2 * np.pi * 2.1 * time_axis)
    ) ** 3
    clean_voice *= 0.20 * syllables
    accompaniment = (
        0.10 * np.sin(2 * np.pi * 110 * time_axis)
        + 0.075 * np.sin(2 * np.pi * 165 * time_axis)
        + 0.06 * np.sin(2 * np.pi * 220 * time_axis)
        + 0.06
        * np.maximum(0, np.sin(2 * np.pi * 2 * time_axis)) ** 30
        * np.sin(2 * np.pi * 3000 * time_axis)
    )
    mixture = np.stack(
        [clean_voice + accompaniment, clean_voice + 0.8 * accompaniment],
    ).astype(np.float32)
    input_path = tmp_path / "synthetic_mix.wav"
    sf.write(input_path, mixture.T, sample_rate, subtype="PCM_16")

    process = psutil.Process()
    peak_rss = process.memory_info().rss
    stop_monitor = threading.Event()

    def monitor_memory():
        nonlocal peak_rss
        while not stop_monitor.wait(0.05):
            peak_rss = max(peak_rss, process.memory_info().rss)

    monitor = threading.Thread(target=monitor_memory, daemon=True)
    monitor.start()
    started = time.perf_counter()
    try:
        result = VocalSeparator(configured_model).separate(
            input_path,
            SeparationConfig(include_instrumental=True),
        )
    finally:
        elapsed = time.perf_counter() - started
        stop_monitor.set()
        monitor.join()
    peak_rss = max(peak_rss, process.memory_info().rss)

    assert result.vocals.shape == mixture.shape
    assert result.instrumental is not None
    assert result.instrumental.shape == mixture.shape
    assert result.sample_rate == sample_rate
    assert result.duration_sec == pytest.approx(duration)
    assert np.isfinite(result.vocals).all()
    assert np.sqrt(np.mean(result.vocals**2)) > 0.5 * np.sqrt(np.mean(clean_voice**2))

    output_mono = result.vocals.mean(axis=0)
    mixture_mono = mixture.mean(axis=0)

    def sdr(reference, estimate):
        return 10 * np.log10(
            np.sum(reference**2) / (np.sum((estimate - reference) ** 2) + 1e-12)
        )

    output_rms = np.sqrt(np.mean(result.vocals**2))
    mix_rms = np.sqrt(np.mean(mixture**2))
    mixture_sdr = sdr(clean_voice, mixture_mono)
    voice_sdr = sdr(clean_voice, output_mono)
    assert voice_sdr > mixture_sdr + 3.0
    record_property("scnet_elapsed_seconds", elapsed)
    record_property("scnet_peak_rss_bytes", peak_rss)
    record_property("input_rms", float(mix_rms))
    record_property("vocal_rms", float(output_rms))
    record_property("mixture_sdr_db", float(mixture_sdr))
    record_property("synthetic_voice_sdr_db", float(voice_sdr))
    record_property("sdr_improvement_db", float(voice_sdr - mixture_sdr))
    print(
        "SCNet smoke: "
        f"elapsed={elapsed:.2f}s, peak_rss={peak_rss / 1024**2:.1f}MiB, "
        f"mix_rms={mix_rms:.5f}, vocal_rms={output_rms:.5f}, "
        f"mixture_SDR={mixture_sdr:.2f}dB, "
        f"synthetic_voice_SDR={voice_sdr:.2f}dB, "
        f"improvement={voice_sdr - mixture_sdr:.2f}dB"
    )
