"""CPU SCNet inference with external STFT/iSTFT and overlap-add."""

from __future__ import annotations

import hashlib
import os
import threading
import time
from dataclasses import dataclass
from fractions import Fraction
from pathlib import Path
from typing import Optional

import numpy as np
from numpy.lib.stride_tricks import sliding_window_view
from scipy.signal import resample_poly

from app.audio_engine import load_audio_file


MODEL_NAME = "SCNet"
MODEL_VERSION = "e71bcdb42bce1d62b7fae25ba90fcbcf90f73f46"
MODEL_FILENAME = "scnet.int8.onnx"
MODEL_SHA256 = "98228931494151762a1c4ab1ec7899a894b1f81fd4a509921a9d2f9bacc50845"
MODEL_SAMPLE_RATE = 44_100
FFT_SIZE = 4_096
HOP_SIZE = 1_024
SEGMENT_SAMPLES = 485_100
MODEL_FRAMES = 476
MODEL_FREQ_BINS = FFT_SIZE // 2 + 1
STEM_NAMES = ("drums", "bass", "other", "vocals")


class VocalModelUnavailableError(RuntimeError):
    """Raised if the configured SCNet ONNX asset is missing or unusable."""


class VocalModelIntegrityError(RuntimeError):
    """Raised when an SCNet model asset does not match its configured digest."""


class SeparationError(RuntimeError):
    """Raised when source separation cannot complete."""


class SeparationCancelledError(SeparationError):
    """Raised when a caller cancels a long separation job."""


@dataclass(frozen=True)
class SeparationConfig:
    include_instrumental: bool = False
    cancel_event: Optional[threading.Event] = None


@dataclass(frozen=True)
class SeparationResult:
    vocals: np.ndarray
    instrumental: Optional[np.ndarray]
    sample_rate: int
    duration_sec: float
    model_metadata: dict[str, str | int]
    processing_time_sec: float


class VocalSeparator:
    """Loads and reuses the pinned SCNet CPU model for stereo music separation."""

    def __init__(
        self,
        model_path: str | Path | None = None,
        *,
        model_version: str | None = None,
        expected_sha256: str | None = None,
    ) -> None:
        configured_path = model_path or os.getenv("SCNET_MODEL_PATH")
        self.model_path = Path(configured_path) if configured_path else (
            Path(__file__).resolve().parents[1] / "models" / MODEL_FILENAME
        )
        self.model_version = model_version or os.getenv("SCNET_MODEL_VERSION", MODEL_VERSION)
        self.expected_sha256 = (
            expected_sha256 or os.getenv("SCNET_MODEL_SHA256", MODEL_SHA256)
        ).lower()
        self._session = None
        self._session_lock = threading.Lock()
        self._input_name: str | None = None
        self._output_name: str | None = None
        self._model_digest: str | None = None

    def separate(
        self,
        audio_path: str | Path,
        config: SeparationConfig | None = None,
    ) -> SeparationResult:
        config = config or SeparationConfig()
        started = time.perf_counter()
        channels, original_rate = load_audio_file(audio_path, mono=False)
        if channels.ndim != 2 or channels.shape[1] < 2:
            raise SeparationError("Decoded audio is empty or malformed")
        if channels.shape[0] not in (1, 2):
            raise SeparationError("SCNet supports mono or stereo input only")

        mono_input = channels.shape[0] == 1
        model_audio = np.repeat(channels, 2, axis=0) if mono_input else channels
        model_audio = self._resample(model_audio, original_rate, MODEL_SAMPLE_RATE)
        normalized, scale = self._standardize(model_audio)
        session = self._get_session()
        vocals, instrumental = self._separate_chunks(
            session,
            normalized,
            config,
        )
        vocals *= scale
        if instrumental is not None:
            instrumental *= scale

        vocals = self._resample(vocals, MODEL_SAMPLE_RATE, original_rate)
        vocals = self._fit_length(vocals, channels.shape[1])
        if mono_input:
            vocals = vocals.mean(axis=0, keepdims=True, dtype=np.float32)

        if instrumental is not None:
            instrumental = self._resample(instrumental, MODEL_SAMPLE_RATE, original_rate)
            instrumental = self._fit_length(instrumental, channels.shape[1])
            if mono_input:
                instrumental = instrumental.mean(axis=0, keepdims=True, dtype=np.float32)

        if not np.isfinite(vocals).all() or (
            instrumental is not None and not np.isfinite(instrumental).all()
        ):
            raise SeparationError("SCNet returned non-finite audio samples")

        return SeparationResult(
            vocals=vocals.astype(np.float32, copy=False),
            instrumental=instrumental.astype(np.float32, copy=False)
            if instrumental is not None
            else None,
            sample_rate=original_rate,
            duration_sec=channels.shape[1] / original_rate,
            model_metadata={
                "name": MODEL_NAME,
                "version": self.model_version,
                "sha256": self._model_digest or "",
                "sample_rate": MODEL_SAMPLE_RATE,
                "architecture": "SCNet four-stem complex spectrogram ONNX",
            },
            processing_time_sec=time.perf_counter() - started,
        )

    def _get_session(self):
        if self._session is not None:
            return self._session
        with self._session_lock:
            if self._session is not None:
                return self._session
            if not self.model_path.is_file():
                raise VocalModelUnavailableError(
                    f"SCNet model asset not found at {self.model_path}; "
                    "set SCNET_MODEL_PATH to the verified ONNX file"
                )

            digest = self._sha256(self.model_path)
            if digest != self.expected_sha256:
                raise VocalModelIntegrityError(
                    f"SCNet SHA-256 mismatch for {self.model_path}: "
                    f"expected {self.expected_sha256}, received {digest}"
                )
            try:
                import onnxruntime as ort
            except ImportError as exc:
                raise VocalModelUnavailableError(
                    "onnxruntime is required for SCNet inference"
                ) from exc

            options = ort.SessionOptions()
            options.execution_mode = ort.ExecutionMode.ORT_SEQUENTIAL
            options.intra_op_num_threads = max(1, min(os.cpu_count() or 1, 4))
            options.enable_cpu_mem_arena = False
            options.enable_mem_pattern = False
            try:
                session = ort.InferenceSession(
                    str(self.model_path),
                    sess_options=options,
                    providers=["CPUExecutionProvider"],
                )
            except (OSError, RuntimeError, ValueError) as exc:
                raise VocalModelUnavailableError(
                    f"Could not initialize the SCNet ONNX model: {exc}"
                ) from exc

            inputs = session.get_inputs()
            outputs = session.get_outputs()
            if len(inputs) != 1 or len(outputs) != 1:
                raise VocalModelIntegrityError(
                    "SCNet graph must have exactly one input and one output tensor"
                )
            expected_input_shape = [1, 4, MODEL_FREQ_BINS, MODEL_FRAMES]
            expected_output_shape = [1, 16, MODEL_FREQ_BINS, MODEL_FRAMES]
            if list(inputs[0].shape) != expected_input_shape or list(outputs[0].shape) != expected_output_shape:
                raise VocalModelIntegrityError(
                    "SCNet graph tensor contract mismatch: expected "
                    f"{expected_input_shape} -> {expected_output_shape}, received "
                    f"{inputs[0].shape} -> {outputs[0].shape}"
                )
            if inputs[0].type != "tensor(float)" or outputs[0].type != "tensor(float)":
                raise VocalModelIntegrityError("SCNet graph must use float32 input and output")

            self._input_name = inputs[0].name
            self._output_name = outputs[0].name
            self._model_digest = digest
            self._session = session
            return self._session

    def _separate_chunks(
        self,
        session,
        audio: np.ndarray,
        config: SeparationConfig,
    ) -> tuple[np.ndarray, Optional[np.ndarray]]:
        channels, sample_count = audio.shape
        segment = SEGMENT_SAMPLES
        step = max(1, int(segment * 0.25))
        border = segment - step
        use_reflect_border = sample_count > 2 * border
        if use_reflect_border:
            padded = np.pad(audio, ((0, 0), (border, border)), mode="reflect")
        else:
            padded = audio

        total_samples = padded.shape[1]
        starts = [0]
        while starts[-1] + segment < total_samples:
            starts.append(starts[-1] + step)
        vocals_acc = np.zeros((channels, total_samples), dtype=np.float32)
        instrumental_acc = (
            np.zeros((channels, total_samples), dtype=np.float32)
            if config.include_instrumental
            else None
        )
        weight_sum = np.zeros(total_samples, dtype=np.float32)
        fade = int(segment * 0.1)

        for chunk_index, start in enumerate(starts):
            if config.cancel_event is not None and config.cancel_event.is_set():
                raise SeparationCancelledError("Vocal separation was cancelled")
            length = min(segment, total_samples - start)
            segment_audio = np.zeros((channels, segment), dtype=np.float32)
            segment_audio[:, :length] = padded[:, start : start + length]
            if length < segment and length > segment // 2:
                indices = np.arange(length, segment)
                period = 2 * (length - 1)
                reflected = indices % period
                reflected = np.where(reflected < length, reflected, period - reflected)
                segment_audio[:, length:] = segment_audio[:, reflected]

            chunk_stems = self._infer_segment(session, segment_audio)
            weights = np.ones(length, dtype=np.float32)
            if chunk_index > 0:
                leading = min(fade, length)
                weights[:leading] = np.arange(leading, dtype=np.float32) / max(fade - 1, 1)
            if chunk_index < len(starts) - 1:
                trailing_start = max(0, segment - fade)
                if length > trailing_start:
                    indices = np.arange(trailing_start, length)
                    weights[trailing_start:] = np.minimum(
                        weights[trailing_start:],
                        (segment - 1 - indices) / max(fade - 1, 1),
                    )

            target = slice(start, start + length)
            vocals_acc[:, target] += chunk_stems[3, :, :length] * weights
            if instrumental_acc is not None:
                instrumental_acc[:, target] += chunk_stems[:3, :, :length].sum(axis=0) * weights
            weight_sum[target] += weights

        if np.any(weight_sum <= 0):
            raise SeparationError("Overlap-add left uncovered output samples")
        vocals_acc /= weight_sum[np.newaxis, :]
        if instrumental_acc is not None:
            instrumental_acc /= weight_sum[np.newaxis, :]

        if use_reflect_border:
            vocals_acc = vocals_acc[:, border : border + sample_count]
            if instrumental_acc is not None:
                instrumental_acc = instrumental_acc[:, border : border + sample_count]
        return vocals_acc, instrumental_acc

    def _infer_segment(self, session, audio: np.ndarray) -> np.ndarray:
        channels, length = audio.shape
        stft_length = max(length, (MODEL_FRAMES - 1) * HOP_SIZE)
        normalized = np.zeros((channels, stft_length), dtype=np.float32)
        normalized[:, :length] = audio

        tensor = np.empty((1, 4, MODEL_FREQ_BINS, MODEL_FRAMES), dtype=np.float32)
        for channel in range(2):
            samples = normalized[channel]
            padded = np.pad(samples, (FFT_SIZE // 2, FFT_SIZE // 2), mode="reflect")
            frames = sliding_window_view(padded, FFT_SIZE)[::HOP_SIZE][:MODEL_FRAMES]
            if frames.shape[0] != MODEL_FRAMES:
                raise SeparationError("SCNet STFT produced an unexpected frame count")
            spectrum = (
                np.fft.rfft(frames, axis=1).astype(np.complex64)
                / np.sqrt(FFT_SIZE)
            )
            tensor[0, channel * 2] = spectrum.real.T
            tensor[0, channel * 2 + 1] = spectrum.imag.T

        try:
            predicted = session.run(
                [self._output_name],
                {self._input_name: tensor},
            )[0]
        except Exception as exc:
            raise SeparationError(f"SCNet inference failed: {exc}") from exc

        expected_shape = (1, 16, MODEL_FREQ_BINS, MODEL_FRAMES)
        if predicted.shape != expected_shape or not np.isfinite(predicted).all():
            raise SeparationError("SCNet returned malformed or non-finite stem tensors")

        complex_stems = predicted.reshape(
            1,
            4,
            2,
            2,
            MODEL_FREQ_BINS,
            MODEL_FRAMES,
        )[0]
        output_length = (MODEL_FRAMES - 1) * HOP_SIZE + FFT_SIZE
        window_sum = np.zeros(output_length, dtype=np.float64)
        for frame in range(MODEL_FRAMES):
            start = frame * HOP_SIZE
            window_sum[start : start + FFT_SIZE] += 1.0

        stems = np.empty((4, 2, length), dtype=np.float32)
        for stem in range(4):
            for channel in range(2):
                spectrum = (
                    complex_stems[stem, channel, 0]
                    + 1j * complex_stems[stem, channel, 1]
                ).T
                frames = np.fft.irfft(
                    spectrum * np.sqrt(FFT_SIZE),
                    n=FFT_SIZE,
                    axis=1,
                )
                reconstructed = np.zeros(output_length, dtype=np.float64)
                for frame_index, frame in enumerate(frames):
                    start = frame_index * HOP_SIZE
                    reconstructed[start : start + FFT_SIZE] += frame
                reconstructed /= window_sum
                first_sample = FFT_SIZE // 2
                stems[stem, channel] = reconstructed[
                    first_sample : first_sample + length
                ].astype(np.float32)
        return stems

    @staticmethod
    def _standardize(audio: np.ndarray) -> tuple[np.ndarray, float]:
        mean_channel = audio.mean(axis=0, dtype=np.float64)
        mean = float(mean_channel.mean())
        deviation = float(mean_channel.std(ddof=1)) if mean_channel.size > 1 else 0.0
        scale = deviation + 1e-8
        normalized = ((audio - mean) / scale).astype(np.float32, copy=False)
        return normalized, scale

    @staticmethod
    def _resample(audio: np.ndarray, source_rate: int, target_rate: int) -> np.ndarray:
        if source_rate == target_rate:
            return audio.astype(np.float32, copy=False)
        ratio = Fraction(target_rate, source_rate)
        original_length = audio.shape[-1]
        resampled = resample_poly(
            audio,
            up=ratio.numerator,
            down=ratio.denominator,
            axis=-1,
        ).astype(np.float32, copy=False)
        return VocalSeparator._fit_length(
            resampled,
            round(original_length * target_rate / source_rate),
        )

    @staticmethod
    def _fit_length(audio: np.ndarray, sample_count: int) -> np.ndarray:
        if audio.shape[-1] >= sample_count:
            return audio[..., :sample_count]
        return np.pad(
            audio,
            [(0, 0)] * (audio.ndim - 1) + [(0, sample_count - audio.shape[-1])],
        )

    @staticmethod
    def _sha256(path: Path) -> str:
        digest = hashlib.sha256()
        with path.open("rb") as model_file:
            for block in iter(lambda: model_file.read(1024 * 1024), b""):
                digest.update(block)
        return digest.hexdigest()
