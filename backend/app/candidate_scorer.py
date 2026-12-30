"""Score vocal clip candidates using singing, continuity, coverage, and separation."""

from __future__ import annotations

from dataclasses import dataclass

import numpy as np

from app.detection_config import DetectionConfig
from app.singing_detector import VocalActivityRegion, VocalDetectionResult


@dataclass(frozen=True)
class SegmentCandidate:
    onset_sec: float
    region_start_sec: float
    region_end_sec: float
    clip_start_sec: float
    clip_end_sec: float
    quality_score: float
    singing_score: float
    vocal_coverage: float
    detection_stability: float
    continuity: float
    vocal_rms: float
    vocal_to_instrument_ratio: float | None
    duration_sec: float


class CandidateScorer:
    """Compute a ranking score; the score is not a confidence probability."""

    def __init__(self, config: DetectionConfig) -> None:
        self.config = config

    def score(
        self,
        region: VocalActivityRegion,
        detection: VocalDetectionResult,
        vocal_stem: np.ndarray,
        instrumental_stem: np.ndarray | None,
        sample_rate: int,
    ) -> SegmentCandidate | None:
        if region.kind != "singing":
            return None
        duration_sec = vocal_stem.shape[-1] / sample_rate
        clip_duration = self.config.clip_duration_sec
        if duration_sec < clip_duration:
            return None
        if region.end_sec - region.start_sec < self.config.minimum_candidate_vocal_sec:
            return None

        clip_start = min(
            max(region.onset_sec - clip_duration / 2, 0.0),
            duration_sec - clip_duration,
        )
        start_sample = round(clip_start * sample_rate)
        clip_sample_count = round(clip_duration * sample_rate)
        start_sample = min(start_sample, vocal_stem.shape[-1] - clip_sample_count)
        end_sample = start_sample + clip_sample_count
        clip_start = start_sample / sample_rate
        clip_end = end_sample / sample_rate

        active_frames = (
            (detection.frame_times_sec >= clip_start)
            & (detection.frame_times_sec < clip_end)
        )
        frame_mask = detection.singing_activity[active_frames]
        coverage = float(np.mean(frame_mask)) if frame_mask.size else 0.0
        if coverage < self.config.minimum_clip_activity_fraction:
            return None

        vocals = self._mono(vocal_stem)[start_sample:end_sample]
        vocal_rms = self._rms(vocals)
        if vocal_rms < 1e-5:
            return None
        instrumental_rms: float | None = None
        if instrumental_stem is not None:
            accompaniment = self._mono(instrumental_stem)[start_sample:end_sample]
            instrumental_rms = self._rms(accompaniment)
            ratio = vocal_rms / max(vocal_rms + instrumental_rms, 1e-12)
            if ratio < self.config.minimum_vocal_to_instrument_ratio:
                return None
        else:
            ratio = None

        score_values = detection.singing_scores[
            (detection.frame_times_sec >= region.start_sec)
            & (detection.frame_times_sec < region.end_sec)
        ]
        active_values = detection.singing_activity[
            (detection.frame_times_sec >= region.start_sec)
            & (detection.frame_times_sec < region.end_sec)
        ]
        singing_score = float(np.mean(score_values)) if score_values.size else (
            region.mean_singing_score
        )
        detection_stability = float(np.mean(active_values)) if active_values.size else 0.0
        continuity = min(
            (region.end_sec - region.start_sec) / self.config.clip_duration_sec,
            1.0,
        )
        coverage_score = min(
            coverage / max(self.config.minimum_clip_activity_fraction * 2, 1e-12),
            1.0,
        )

        components = [
            (0.50, singing_score),
            (0.15, continuity),
            (0.15, coverage_score),
            (0.10, detection_stability),
        ]
        if ratio is not None:
            components.append((0.10, ratio))
        total_weight = sum(weight for weight, _ in components)
        quality_score = sum(weight * value for weight, value in components) / total_weight
        if quality_score < self.config.minimum_quality_score:
            return None

        return SegmentCandidate(
            onset_sec=region.onset_sec,
            region_start_sec=region.start_sec,
            region_end_sec=region.end_sec,
            clip_start_sec=clip_start,
            clip_end_sec=clip_end,
            quality_score=quality_score,
            singing_score=singing_score,
            vocal_coverage=coverage,
            detection_stability=detection_stability,
            continuity=continuity,
            vocal_rms=vocal_rms,
            vocal_to_instrument_ratio=ratio,
            duration_sec=clip_duration,
        )

    @staticmethod
    def _mono(audio: np.ndarray) -> np.ndarray:
        if audio.ndim == 1:
            return audio
        if audio.ndim == 2:
            return audio.mean(axis=0, dtype=np.float32)
        raise ValueError("Vocal and instrumental stems must be mono or channel-first")

    @staticmethod
    def _rms(audio: np.ndarray) -> float:
        if audio.size == 0:
            return 0.0
        return float(np.sqrt(np.mean(np.square(audio, dtype=np.float64))))
