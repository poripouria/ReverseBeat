"""Configuration for singing activity detection and clip selection."""

from dataclasses import dataclass


@dataclass(frozen=True)
class DetectionConfig:
    model_window_hop_sec: float = 1.0
    singing_score_threshold: float = 0.63
    voice_score_threshold: float = 0.5
    speech_score_threshold: float = 0.63
    median_smoothing_frames: int = 3
    maximum_gap_sec: float = 0.16
    minimum_region_sec: float = 0.24
    onset_search_before_sec: float = 0.25
    onset_search_after_sec: float = 0.10
    minimum_candidate_vocal_sec: float = 1.2
    minimum_clip_activity_fraction: float = 0.15
    minimum_vocal_to_instrument_ratio: float = 0.15
    minimum_quality_score: float = 0.55
    minimum_alternative_distance_sec: float = 6.0
    clip_duration_sec: float = 8.0
    maximum_candidates: int = 4

    def __post_init__(self) -> None:
        positive = {
            "model_window_hop_sec": self.model_window_hop_sec,
            "maximum_gap_sec": self.maximum_gap_sec,
            "minimum_region_sec": self.minimum_region_sec,
            "minimum_candidate_vocal_sec": self.minimum_candidate_vocal_sec,
            "minimum_alternative_distance_sec": self.minimum_alternative_distance_sec,
            "clip_duration_sec": self.clip_duration_sec,
        }
        if any(value <= 0 for value in positive.values()):
            raise ValueError("Detection durations must be positive")
        thresholds = (
            self.singing_score_threshold,
            self.voice_score_threshold,
            self.speech_score_threshold,
            self.minimum_clip_activity_fraction,
            self.minimum_vocal_to_instrument_ratio,
            self.minimum_quality_score,
        )
        if any(not 0.0 <= value <= 1.0 for value in thresholds):
            raise ValueError("Detection thresholds must be between zero and one")
        if self.median_smoothing_frames < 1 or self.maximum_candidates < 1:
            raise ValueError("Smoothing and candidate counts must be positive")
        if self.onset_search_before_sec < 0 or self.onset_search_after_sec < 0:
            raise ValueError("Onset search intervals cannot be negative")
