"""Singing activity classification over overlapping mix and vocal-stem windows."""

from __future__ import annotations

import hashlib
import os
from dataclasses import dataclass
from pathlib import Path
from typing import Protocol

import numpy as np
from scipy.signal import resample_poly

from app.detection_config import DetectionConfig
from app.vocal_onset import VocalOnsetRefiner


ELEMUSIC_MODEL_SHA256 = "3eec60ae739c4ab8efc53d91644b0fb6d0bbc964f23733c30e39e2f72b197661"


class SingingModelUnavailableError(RuntimeError):
    """Raised when the configured singing model or its optional runtime is missing."""


class SingingModelIntegrityError(RuntimeError):
    """Raised when the configured singing-model weights do not match the pinned digest."""


class SingingDetectionError(RuntimeError):
    """Raised when the classifier returns invalid scores or incompatible outputs."""


@dataclass(frozen=True)
class ClassifierPrediction:
    voice_score: float
    speech_score: float
    singing_score: float
    frame_scores: np.ndarray


class SingingClassifier(Protocol):
    sample_rate: int
    window_seconds: float
    frame_count: int
    model_name: str
    model_version: str

    def predict(self, mix: np.ndarray, vocal_stem: np.ndarray) -> ClassifierPrediction:
        """Classify one model-contract-sized pair of mono windows."""


class ElemusicSingingClassifier:
    """Local adapter for elemusic-voicedetect-v1; weights are never downloaded here."""

    sample_rate = 16_000
    window_seconds = 3.0
    frame_count = 38
    model_name = "elemusic-voicedetect-v1"

    def __init__(self, model, extractor, torch_module, model_version: str) -> None:
        self._model = model
        self._extractor = extractor
        self._torch = torch_module
        self.model_version = model_version

    @classmethod
    def load_local(cls, model_dir: str | Path) -> "ElemusicSingingClassifier":
        directory = Path(model_dir)
        weights_path = directory / "model.safetensors"
        config_path = directory / "config.json"
        if not weights_path.is_file() or not config_path.is_file():
            raise SingingModelUnavailableError(
                f"Elemusic model files are missing from {directory}; "
                "provide model.safetensors and config.json"
            )

        digest = hashlib.sha256(weights_path.read_bytes()).hexdigest()
        if digest != ELEMUSIC_MODEL_SHA256:
            raise SingingModelIntegrityError(
                f"Elemusic model SHA-256 mismatch: expected {ELEMUSIC_MODEL_SHA256}, "
                f"received {digest}"
            )
        try:
            import torch
            from voicedetect import load_voicedetect_v1
        except ImportError as exc:
            raise SingingModelUnavailableError(
                "Install elemusic-voicedetect==1.0.1 to enable singing detection"
            ) from exc

        try:
            model, extractor, model_config = load_voicedetect_v1(directory)
        except (OSError, RuntimeError, ValueError, KeyError) as exc:
            raise SingingModelIntegrityError(
                f"Could not load the verified Elemusic model at {directory}: {exc}"
            ) from exc
        return cls(
            model=model,
            extractor=extractor,
            torch_module=torch,
            model_version=str(model_config.get("model_version", ELEMUSIC_MODEL_SHA256)),
        )

    def predict(self, mix: np.ndarray, vocal_stem: np.ndarray) -> ClassifierPrediction:
        expected_samples = int(self.sample_rate * self.window_seconds)
        if mix.shape != (expected_samples,) or vocal_stem.shape != (expected_samples,):
            raise SingingDetectionError("Elemusic expects mono 3-second 16 kHz windows")

        try:
            features = self._extractor(
                vocal_stem[None, :].astype(np.float32, copy=False),
                mix[None, :].astype(np.float32, copy=False),
            )
            with self._torch.inference_mode():
                clip_logits, frame_logits = self._model(features, return_frames=True)
                clip_scores = self._torch.sigmoid(clip_logits)[0].cpu().numpy()
                frame_scores = self._torch.sigmoid(frame_logits)[0].cpu().numpy()
        except (RuntimeError, ValueError, TypeError) as exc:
            raise SingingDetectionError(f"Elemusic inference failed: {exc}") from exc

        if clip_scores.shape != (3,) or frame_scores.shape != (3, self.frame_count):
            raise SingingDetectionError("Elemusic returned an unexpected output shape")
        if not np.isfinite(clip_scores).all() or not np.isfinite(frame_scores).all():
            raise SingingDetectionError("Elemusic returned non-finite scores")
        return ClassifierPrediction(
            voice_score=float(clip_scores[0]),
            speech_score=float(clip_scores[1]),
            singing_score=float(clip_scores[2]),
            frame_scores=frame_scores.astype(np.float32, copy=False),
        )


@dataclass(frozen=True)
class VocalActivityRegion:
    kind: str
    start_sec: float
    end_sec: float
    onset_sec: float
    mean_singing_score: float
    mean_voice_score: float
    mean_speech_score: float


@dataclass(frozen=True)
class VocalDetectionResult:
    frame_times_sec: np.ndarray
    singing_scores: np.ndarray
    voice_scores: np.ndarray
    speech_scores: np.ndarray
    singing_activity: np.ndarray
    speech_activity: np.ndarray
    regions: tuple[VocalActivityRegion, ...]
    metadata: dict[str, str | float | bool]


class SingingDetector:
    """Aggregates overlapping model windows and refines activity boundaries."""

    def __init__(
        self,
        classifier: SingingClassifier,
        config: DetectionConfig | None = None,
    ) -> None:
        self.classifier = classifier
        self.config = config or DetectionConfig()
        if classifier.sample_rate <= 0 or classifier.window_seconds <= 0:
            raise ValueError("Classifier sample rate and window duration must be positive")
        if classifier.frame_count < 1:
            raise ValueError("Classifier must return at least one frame score")
        if self.config.model_window_hop_sec >= classifier.window_seconds:
            raise ValueError("Model windows must overlap")
        self._onset_refiner = VocalOnsetRefiner(self.config)

    @classmethod
    def from_environment(
        cls,
        config: DetectionConfig | None = None,
    ) -> "SingingDetector | None":
        model_dir = os.getenv("ELEMUSIC_MODEL_DIR")
        if not model_dir:
            return None
        return cls(ElemusicSingingClassifier.load_local(model_dir), config)

    def detect(
        self,
        mix: np.ndarray,
        vocal_stem: np.ndarray,
        sample_rate: int,
    ) -> VocalDetectionResult:
        if sample_rate <= 0:
            raise ValueError("Sample rate must be positive")
        mix_mono = self._to_mono(mix)
        vocal_mono = self._to_mono(vocal_stem)
        if mix_mono.size == 0 or mix_mono.shape != vocal_mono.shape:
            raise ValueError("Mix and vocal stem must have the same non-empty duration")
        if not np.isfinite(mix_mono).all() or not np.isfinite(vocal_mono).all():
            raise ValueError("Mix and vocal stem must contain only finite samples")

        model_mix = self._resample(mix_mono, sample_rate, self.classifier.sample_rate)
        model_vocals = self._resample(vocal_mono, sample_rate, self.classifier.sample_rate)
        duration_sec = mix_mono.size / sample_rate
        window_samples = round(self.classifier.window_seconds * self.classifier.sample_rate)
        hop_samples = max(
            1,
            round(self.config.model_window_hop_sec * self.classifier.sample_rate),
        )
        final_start = max(0, model_mix.size - window_samples)
        starts = list(range(0, final_start + 1, hop_samples))
        if not starts or starts[-1] != final_start:
            starts.append(final_start)
        if not starts:
            starts = [0]

        frame_step_sec = self.classifier.window_seconds / self.classifier.frame_count
        output_frame_count = max(1, int(np.ceil(duration_sec / frame_step_sec)))
        score_sums = np.zeros((3, output_frame_count), dtype=np.float64)
        score_counts = np.zeros(output_frame_count, dtype=np.float64)
        window_count = len(starts)

        for start_sample in starts:
            mix_window = self._padded_window(model_mix, start_sample, window_samples)
            vocal_window = self._padded_window(model_vocals, start_sample, window_samples)
            prediction = self.classifier.predict(mix_window, vocal_window)
            self._validate_prediction(prediction, self.classifier.frame_count)

            clip_scores = np.asarray(
                [prediction.voice_score, prediction.speech_score, prediction.singing_score],
                dtype=np.float64,
            )
            local_scores = np.sqrt(
                np.clip(prediction.frame_scores.astype(np.float64), 0.0, 1.0)
                * clip_scores[:, None]
            )
            local_times = (
                start_sample / self.classifier.sample_rate
                + (np.arange(self.classifier.frame_count) + 0.5) * frame_step_sec
            )
            frame_indices = np.clip(
                np.floor(local_times / frame_step_sec).astype(int),
                0,
                output_frame_count - 1,
            )
            valid_frames = local_times < duration_sec
            for index, frame_scores in zip(
                frame_indices[valid_frames],
                local_scores.T[valid_frames],
                strict=True,
            ):
                score_sums[:, index] += frame_scores
                score_counts[index] += 1.0

        missing = score_counts == 0
        score_counts[missing] = 1.0
        averaged = score_sums / score_counts[None, :]
        frame_times = (np.arange(output_frame_count) + 0.5) * frame_step_sec
        frame_times = np.minimum(frame_times, duration_sec)

        singing_scores = np.clip(averaged[2], 0.0, 1.0)
        voice_scores = np.clip(averaged[0], 0.0, 1.0)
        speech_scores = np.clip(averaged[1], 0.0, 1.0)
        singing_scores = self._smooth(singing_scores)
        voice_scores = self._smooth(voice_scores)
        speech_scores = self._smooth(speech_scores)

        singing_activity = (singing_scores >= self.config.singing_score_threshold) & (
            voice_scores >= self.config.voice_score_threshold
        )
        speech_activity = (
            (speech_scores >= self.config.speech_score_threshold)
            & (voice_scores >= self.config.voice_score_threshold)
            & (speech_scores > singing_scores)
        )
        singing_activity = self._close_short_gaps(singing_activity)
        speech_activity = self._close_short_gaps(speech_activity)

        regions = self._make_regions(
            singing_activity,
            "singing",
            frame_times,
            frame_step_sec,
            singing_scores,
            voice_scores,
            speech_scores,
            vocal_mono,
            sample_rate,
        )
        regions.extend(
            self._make_regions(
                speech_activity,
                "speech",
                frame_times,
                frame_step_sec,
                singing_scores,
                voice_scores,
                speech_scores,
                vocal_mono,
                sample_rate,
            )
        )
        regions.sort(key=lambda region: (region.onset_sec, region.kind))
        return VocalDetectionResult(
            frame_times_sec=frame_times,
            singing_scores=singing_scores,
            voice_scores=voice_scores,
            speech_scores=speech_scores,
            singing_activity=singing_activity,
            speech_activity=speech_activity,
            regions=tuple(regions),
            metadata={
                "model": self.classifier.model_name,
                "model_version": self.classifier.model_version,
                "model_scores_calibrated": False,
                "sample_rate": self.classifier.sample_rate,
                "window_seconds": self.classifier.window_seconds,
                "window_hop_seconds": self.config.model_window_hop_sec,
                "overlapping_windows": window_count,
                "frame_resolution_seconds": frame_step_sec,
                "onset_refinement": "stem RMS + spectral flux + model frame scores",
            },
        )

    @staticmethod
    def _to_mono(audio: np.ndarray) -> np.ndarray:
        samples = np.asarray(audio, dtype=np.float32)
        if samples.ndim == 1:
            return samples
        if samples.ndim == 2 and samples.shape[0] in (1, 2):
            return samples.mean(axis=0, dtype=np.float32)
        raise ValueError("Audio must be mono or channel-first mono/stereo")

    @staticmethod
    def _resample(audio: np.ndarray, source_rate: int, target_rate: int) -> np.ndarray:
        if source_rate == target_rate:
            return audio.astype(np.float32, copy=False)
        from fractions import Fraction

        ratio = Fraction(target_rate, source_rate)
        converted = resample_poly(
            audio,
            up=ratio.numerator,
            down=ratio.denominator,
        ).astype(np.float32, copy=False)
        expected = round(audio.size * target_rate / source_rate)
        if converted.size > expected:
            converted = converted[:expected]
        elif converted.size < expected:
            converted = np.pad(converted, (0, expected - converted.size))
        return converted

    @staticmethod
    def _padded_window(audio: np.ndarray, start: int, count: int) -> np.ndarray:
        window = audio[start : start + count]
        if window.size < count:
            window = np.pad(window, (0, count - window.size))
        return np.ascontiguousarray(window, dtype=np.float32)

    def _smooth(self, scores: np.ndarray) -> np.ndarray:
        size = self.config.median_smoothing_frames
        if size == 1:
            return scores
        from scipy.ndimage import median_filter

        return median_filter(scores, size=size, mode="nearest")

    def _close_short_gaps(self, activity: np.ndarray) -> np.ndarray:
        max_gap = int(
            self.config.maximum_gap_sec
            * self.classifier.frame_count
            / self.classifier.window_seconds
        )
        if max_gap < 1 or not activity.any():
            return activity
        result = activity.copy()
        transitions = np.diff(np.r_[False, activity, False].astype(np.int8))
        ends = np.flatnonzero(transitions == -1)
        starts = np.flatnonzero(transitions == 1)
        for prior_end, next_start in zip(ends[:-1], starts[1:], strict=True):
            if next_start - prior_end <= max_gap:
                result[prior_end:next_start] = True
        return result

    def _make_regions(
        self,
        activity: np.ndarray,
        kind: str,
        frame_times: np.ndarray,
        frame_step_sec: float,
        singing_scores: np.ndarray,
        voice_scores: np.ndarray,
        speech_scores: np.ndarray,
        vocal_stem: np.ndarray,
        sample_rate: int,
    ) -> list[VocalActivityRegion]:
        transitions = np.diff(np.r_[False, activity, False].astype(np.int8))
        starts = np.flatnonzero(transitions == 1)
        ends = np.flatnonzero(transitions == -1)
        regions: list[VocalActivityRegion] = []
        for start, end in zip(starts, ends, strict=True):
            start_sec = float(frame_times[start])
            end_sec = float(
                min(
                    frame_times[min(end - 1, len(frame_times) - 1)] + frame_step_sec,
                    vocal_stem.size / sample_rate,
                )
            )
            if end_sec - start_sec < self.config.minimum_region_sec:
                continue
            kind_scores = singing_scores if kind == "singing" else speech_scores
            onset_sec = self._onset_refiner.refine(
                coarse_start_sec=start_sec,
                region_end_sec=end_sec,
                frame_times_sec=frame_times,
                singing_scores=kind_scores,
                vocal_stem=vocal_stem,
                sample_rate=sample_rate,
                score_threshold=(
                    self.config.singing_score_threshold
                    if kind == "singing"
                    else self.config.speech_score_threshold
                ),
            )
            regions.append(
                VocalActivityRegion(
                    kind=kind,
                    start_sec=start_sec,
                    end_sec=end_sec,
                    onset_sec=onset_sec,
                    mean_singing_score=float(np.mean(singing_scores[start:end])),
                    mean_voice_score=float(np.mean(voice_scores[start:end])),
                    mean_speech_score=float(np.mean(speech_scores[start:end])),
                )
            )
        return regions

    @staticmethod
    def _validate_prediction(
        prediction: ClassifierPrediction,
        expected_frame_count: int,
    ) -> None:
        clip_scores = (
            prediction.voice_score,
            prediction.speech_score,
            prediction.singing_score,
        )
        if any(not np.isfinite(score) or not 0.0 <= score <= 1.0 for score in clip_scores):
            raise SingingDetectionError("Classifier clip scores must be finite values in [0, 1]")
        frame_scores = np.asarray(prediction.frame_scores)
        if frame_scores.shape != (3, expected_frame_count):
            raise SingingDetectionError(
                "Classifier frame scores must match its declared frame count"
            )
        if not np.isfinite(frame_scores).all() or np.any(frame_scores < 0) or np.any(frame_scores > 1):
            raise SingingDetectionError("Classifier frame scores must be finite values in [0, 1]")
