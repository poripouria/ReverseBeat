"""Deterministic earliest-suitable vocal segment selection."""

from __future__ import annotations

from dataclasses import dataclass

from app.candidate_scorer import CandidateScorer, SegmentCandidate
from app.detection_config import DetectionConfig
from app.singing_detector import VocalDetectionResult


class CandidateSelectionError(ValueError):
    """Raised when a requested alternative candidate does not exist."""


@dataclass(frozen=True)
class SegmentSelection:
    selected: SegmentCandidate | None
    alternatives: tuple[SegmentCandidate, ...]
    valid_candidates: tuple[SegmentCandidate, ...]


class SegmentSelector:
    def __init__(self, config: DetectionConfig | None = None) -> None:
        self.config = config or DetectionConfig()
        self.scorer = CandidateScorer(self.config)

    def select(
        self,
        detection: VocalDetectionResult,
        vocal_stem: np.ndarray,
        sample_rate: int,
        *,
        instrumental_stem: np.ndarray | None = None,
        candidate_index: int = 0,
    ) -> SegmentSelection:
        if sample_rate <= 0:
            raise ValueError("Sample rate must be positive")
        if candidate_index < 0:
            raise CandidateSelectionError("Candidate index must be non-negative")
        if instrumental_stem is not None and instrumental_stem.shape[-1] != vocal_stem.shape[-1]:
            raise ValueError("Instrumental and vocal stems must have matching durations")

        scored: list[SegmentCandidate] = []
        for region in detection.regions:
            candidate = self.scorer.score(
                region,
                detection,
                vocal_stem,
                instrumental_stem,
                sample_rate,
            )
            if candidate is not None:
                scored.append(candidate)
        scored.sort(key=lambda candidate: candidate.onset_sec)

        distinct: list[SegmentCandidate] = []
        for candidate in scored:
            if all(
                abs(candidate.onset_sec - prior.onset_sec)
                >= self.config.minimum_alternative_distance_sec
                for prior in distinct
            ):
                distinct.append(candidate)
            if len(distinct) == self.config.maximum_candidates:
                break

        if candidate_index >= len(distinct):
            if not distinct:
                if candidate_index > 0:
                    raise CandidateSelectionError("No validated candidates are available")
                return SegmentSelection(None, (), ())
            raise CandidateSelectionError(
                f"Candidate {candidate_index} is unavailable; "
                f"only {len(distinct)} validated candidates exist"
            )

        selected = distinct[candidate_index]
        alternatives = tuple(
            candidate for i, candidate in enumerate(distinct) if i != candidate_index
        )
        return SegmentSelection(selected, alternatives, tuple(distinct))
