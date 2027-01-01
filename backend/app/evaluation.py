"""Song-level evaluation for local, licensed Persian and English test tracks."""

from __future__ import annotations

import argparse
import json
import threading
import time
from dataclasses import dataclass, replace
from pathlib import Path
from typing import Iterable

import numpy as np

from app.audio_engine import AudioEngine
from app.singing_detector import SingingDetector
from app.vocal_separator import VocalSeparator


@dataclass(frozen=True)
class EvaluationTrack:
    track_id: str
    audio_file: Path
    language: str
    split: str
    duration_sec: float
    vocal_regions: tuple[tuple[float, float], ...]
    vocal_onsets: tuple[float, ...]
    expected_clip_onset_sec: float | None = None
    style: str | None = None
    notes: str | None = None


class PeakRssMonitor:
    def __init__(self) -> None:
        import psutil

        self._process = psutil.Process()
        self.peak_bytes = self._process.memory_info().rss
        self._stop = threading.Event()
        self._thread = threading.Thread(target=self._sample, daemon=True)

    def __enter__(self) -> "PeakRssMonitor":
        self._thread.start()
        return self

    def __exit__(self, exc_type, exc_value, traceback) -> None:
        self._stop.set()
        self._thread.join()
        self.peak_bytes = max(self.peak_bytes, self._process.memory_info().rss)

    def _sample(self) -> None:
        while not self._stop.wait(0.02):
            self.peak_bytes = max(self.peak_bytes, self._process.memory_info().rss)


def load_manifest(manifest_path: str | Path) -> list[EvaluationTrack]:
    path = Path(manifest_path).resolve()
    data = json.loads(path.read_text(encoding="utf-8"))
    if data.get("schema_version") != 1 or not isinstance(data.get("tracks"), list):
        raise ValueError("Manifest must have schema_version 1 and a tracks array")

    tracks: list[EvaluationTrack] = []
    ids: set[str] = set()
    files: set[Path] = set()
    for item in data["tracks"]:
        track_id = str(item["track_id"])
        if track_id in ids:
            raise ValueError(f"Duplicate track_id {track_id!r}; annotations must be song-level")
        ids.add(track_id)
        audio_file = (path.parent / item["audio_file"]).resolve()
        if audio_file in files:
            raise ValueError(f"Audio file appears more than once: {audio_file}")
        files.add(audio_file)
        if not audio_file.is_file():
            raise FileNotFoundError(f"Evaluation audio file not found: {audio_file}")

        language = item["language"]
        if language not in {"fa", "en", "und"}:
            raise ValueError(f"Unsupported language code for {track_id}: {language}")
        split = item["split"]
        if split not in {"validation", "test"}:
            raise ValueError(f"Each evaluation song needs a validation or test split: {track_id}")
        duration = float(item["duration_sec"])
        regions = tuple(
            (float(region["start_sec"]), float(region["end_sec"]))
            for region in item["vocal_regions"]
        )
        onsets = tuple(float(value) for value in item["vocal_onsets_sec"])
        expected_clip_onset = item.get("expected_clip_onset_sec")
        if expected_clip_onset is not None:
            expected_clip_onset = float(expected_clip_onset)
        if duration <= 0 or any(
            start < 0 or end <= start or end > duration for start, end in regions
        ):
            raise ValueError(f"Invalid duration or vocal region bounds for {track_id}")
        if any(onset < 0 or onset > duration for onset in onsets):
            raise ValueError(f"Invalid vocal onset for {track_id}")
        if expected_clip_onset is not None and not 0 <= expected_clip_onset <= duration:
            raise ValueError(f"Invalid expected clip onset for {track_id}")
        tracks.append(
            EvaluationTrack(
                track_id=track_id,
                audio_file=audio_file,
                language=language,
                split=split,
                duration_sec=duration,
                vocal_regions=regions,
                vocal_onsets=onsets,
                expected_clip_onset_sec=expected_clip_onset,
                style=item.get("style"),
                notes=item.get("notes"),
            )
        )
    return tracks


def binary_metrics(
    truth: np.ndarray,
    prediction: np.ndarray,
) -> dict[str, int | float | None]:
    if truth.shape != prediction.shape:
        raise ValueError("Truth and prediction arrays must have identical shapes")
    true_positive = int(np.count_nonzero(truth & prediction))
    false_positive = int(np.count_nonzero(~truth & prediction))
    false_negative = int(np.count_nonzero(truth & ~prediction))
    true_negative = int(np.count_nonzero(~truth & ~prediction))
    return _metrics_from_counts(true_positive, false_positive, false_negative, true_negative)


def _metrics_from_counts(
    true_positive: int,
    false_positive: int,
    false_negative: int,
    true_negative: int,
) -> dict[str, int | float | None]:
    precision = true_positive / (true_positive + false_positive) if (
        true_positive + false_positive
    ) else None
    recall = true_positive / (true_positive + false_negative) if (
        true_positive + false_negative
    ) else None
    f1 = (
        2 * precision * recall / (precision + recall)
        if precision is not None and recall is not None and precision + recall
        else None
    )
    false_positive_rate = false_positive / (false_positive + true_negative) if (
        false_positive + true_negative
    ) else None
    return {
        "true_positive": true_positive,
        "false_positive": false_positive,
        "false_negative": false_negative,
        "true_negative": true_negative,
        "precision": precision,
        "recall": recall,
        "f1": f1,
        "instrumental_false_positive_rate": false_positive_rate,
    }


def calibration_metrics(
    scores: np.ndarray,
    truth: np.ndarray,
    bin_count: int = 10,
) -> dict:
    if scores.shape != truth.shape:
        raise ValueError("Scores and truth arrays must have identical shapes")
    if bin_count < 1:
        raise ValueError("Calibration requires at least one bin")
    if not np.isfinite(scores).all() or np.any(scores < 0) or np.any(scores > 1):
        raise ValueError("Calibration scores must be finite values in [0, 1]")
    bins: list[dict[str, int | float]] = []
    total = max(1, scores.size)
    ece = 0.0
    for index in range(bin_count):
        lower = index / bin_count
        upper = (index + 1) / bin_count
        members = (scores >= lower) & (
            scores <= upper if index == bin_count - 1 else scores < upper
        )
        count = int(np.count_nonzero(members))
        mean_score = float(np.mean(scores[members])) if count else 0.0
        observed_rate = float(np.mean(truth[members])) if count else 0.0
        ece += count / total * abs(mean_score - observed_rate)
        bins.append(
            {
                "count": count,
                "score_sum": float(np.sum(scores[members])),
                "positive_sum": int(np.count_nonzero(truth[members])),
                "mean_score": mean_score,
                "observed_rate": observed_rate,
            }
        )
    brier = float(np.mean(np.square(scores - truth.astype(np.float64)))) if scores.size else None
    return {
        "expected_calibration_error": ece if scores.size else None,
        "brier_score": brier,
        "reliability_bins": bins,
    }


def threshold_sweep(
    scores: np.ndarray,
    truth: np.ndarray,
    thresholds: tuple[float, ...] = tuple(round(value / 100, 2) for value in range(10, 100, 5)),
) -> list[dict]:
    if scores.shape != truth.shape:
        raise ValueError("Scores and truth arrays must have identical shapes")
    return [
        {
            "threshold": threshold,
            **binary_metrics(truth, scores >= threshold),
        }
        for threshold in thresholds
    ]


def onset_errors(
    expected: Iterable[float],
    predicted: Iterable[float],
    tolerance_sec: float = 0.5,
) -> list[float]:
    remaining = sorted(float(value) for value in predicted)
    errors: list[float] = []
    for expected_time in sorted(float(value) for value in expected):
        if not remaining:
            break
        index = min(range(len(remaining)), key=lambda i: abs(remaining[i] - expected_time))
        error = abs(remaining[index] - expected_time)
        if error <= tolerance_sec:
            errors.append(error)
            remaining.pop(index)
    return errors


def onset_match_counts(
    expected: Iterable[float],
    predicted: Iterable[float],
    tolerance_sec: float = 0.5,
) -> tuple[list[float], int]:
    expected_values = sorted(float(value) for value in expected)
    predicted_values = sorted(float(value) for value in predicted)
    errors = onset_errors(expected_values, predicted_values, tolerance_sec)
    return errors, max(0, len(expected_values) - len(errors))


def _sample_masks(
    track: EvaluationTrack,
    predicted_regions: Iterable[tuple[float, float]],
    frame_step_sec: float,
) -> tuple[np.ndarray, np.ndarray, np.ndarray]:
    times = np.arange(frame_step_sec / 2, track.duration_sec, frame_step_sec)
    truth = np.zeros(times.shape, dtype=bool)
    prediction = np.zeros(times.shape, dtype=bool)
    for start, end in track.vocal_regions:
        truth |= (times >= start) & (times < end)
    for start, end in predicted_regions:
        prediction |= (times >= start) & (times < end)
    return times, truth, prediction


def _expected_clip_start(onset: float, duration: float) -> float | None:
    clip_duration = 8.0
    if duration < clip_duration:
        return None
    return min(max(onset - clip_duration / 2, 0.0), duration - clip_duration)


def _record_metrics(
    track: EvaluationTrack,
    predicted_regions: list[tuple[float, float]],
    predicted_onsets: list[float],
    candidate_onsets: list[float],
    selected_clip: tuple[float, float] | None,
    selected_onset: float | None,
    elapsed_sec: float,
    peak_rss_bytes: int,
    model_score_timeline: tuple[np.ndarray, np.ndarray] | None,
    quality_threshold_sweep: list[dict],
    *,
    frame_step_sec: float,
    onset_tolerance_sec: float,
) -> dict:
    times, truth, prediction = _sample_masks(track, predicted_regions, frame_step_sec)
    scores = None
    calibration = None
    score_sweep = None
    if model_score_timeline is not None:
        source_times, source_scores = model_score_timeline
        scores = np.interp(times, source_times, source_scores)
        calibration = calibration_metrics(scores, truth)
        score_sweep = threshold_sweep(scores, truth)
    errors, onset_misses = onset_match_counts(
        track.vocal_onsets,
        predicted_onsets,
        tolerance_sec=onset_tolerance_sec,
    )
    selection_targets = (
        (track.expected_clip_onset_sec,)
        if track.expected_clip_onset_sec is not None
        else track.vocal_onsets
    )
    selected_success = bool(
        selected_onset is not None
        and selection_targets
        and min(abs(selected_onset - onset) for onset in selection_targets)
        <= onset_tolerance_sec
    )
    candidate_success = bool(
        track.vocal_onsets
        and any(
            abs(candidate - onset) <= onset_tolerance_sec
            for candidate in candidate_onsets
            for onset in track.vocal_onsets
        )
    )

    boundary_accurate = None
    duration_accurate = None
    expected_clip_onset = (
        track.expected_clip_onset_sec
        if track.expected_clip_onset_sec is not None
        else (track.vocal_onsets[0] if track.vocal_onsets else None)
    )
    if selected_clip is not None and expected_clip_onset is not None:
        expected_start = _expected_clip_start(expected_clip_onset, track.duration_sec)
        if expected_start is not None:
            boundary_accurate = abs(selected_clip[0] - expected_start) <= 0.05
            duration_accurate = abs((selected_clip[1] - selected_clip[0]) - 8.0) <= (
                1.0 / 44_100
            )
    return {
        "track_id": track.track_id,
        "language": track.language,
        "split": track.split,
        "notes": track.notes,
        "frame_metrics": binary_metrics(truth, prediction),
        "calibration": calibration,
        "score_threshold_sweep": score_sweep,
        "quality_threshold_sweep": quality_threshold_sweep,
        "onset_errors_sec": errors,
        "onset_misses": onset_misses,
        "unmatched_predicted_onsets": max(0, len(predicted_onsets) - len(errors)),
        "candidate_success": candidate_success,
        "selected_candidate_success": selected_success,
        "clip_boundary_accurate": boundary_accurate,
        "clip_duration_accurate": duration_accurate,
        "processing_time_sec": elapsed_sec,
        "peak_rss_bytes": peak_rss_bytes,
    }


def _summarize(records: list[dict]) -> dict:
    if not records:
        return {"track_count": 0, "metrics": None}
    truth_positive = sum(row["frame_metrics"]["true_positive"] for row in records)
    false_positive = sum(row["frame_metrics"]["false_positive"] for row in records)
    false_negative = sum(row["frame_metrics"]["false_negative"] for row in records)
    true_negative = sum(row["frame_metrics"]["true_negative"] for row in records)
    aggregate = _metrics_from_counts(
        truth_positive,
        false_positive,
        false_negative,
        true_negative,
    )
    errors = [error for row in records for error in row["onset_errors_sec"]]
    selected_values = [
        row["selected_candidate_success"]
        for row in records
        if row["selected_candidate_success"] is not None
    ]
    candidate_values = [
        row["candidate_success"]
        for row in records
        if row["candidate_success"] is not None
    ]
    boundary_values = [
        row["clip_boundary_accurate"]
        for row in records
        if row["clip_boundary_accurate"] is not None
    ]
    duration_values = [
        row["clip_duration_accurate"]
        for row in records
        if row["clip_duration_accurate"] is not None
    ]
    calibration_rows = [row["calibration"] for row in records if row["calibration"]]
    calibration_bins = []
    calibration_sample_count = 0
    for index in range(10):
        count = sum(row["reliability_bins"][index]["count"] for row in calibration_rows)
        score_sum = sum(row["reliability_bins"][index]["score_sum"] for row in calibration_rows)
        positive_sum = sum(
            row["reliability_bins"][index]["positive_sum"] for row in calibration_rows
        )
        calibration_sample_count += count
        calibration_bins.append((count, score_sum, positive_sum))
    pooled_ece = None
    pooled_brier = None
    if calibration_sample_count:
        pooled_ece = sum(
            count / calibration_sample_count
            * abs(score_sum / count - positive_sum / count)
            for count, score_sum, positive_sum in calibration_bins
            if count
        )
        brier_values = [
            (
                calibration["brier_score"],
                sum(item["count"] for item in calibration["reliability_bins"]),
            )
            for calibration in calibration_rows
        ]
        pooled_brier = sum(score * count for score, count in brier_values) / sum(
            count for _, count in brier_values
        )

    threshold_rows = [
        row["score_threshold_sweep"]
        for row in records
        if row.get("score_threshold_sweep") is not None
    ]
    pooled_threshold_sweep = []
    if threshold_rows:
        for index in range(len(threshold_rows[0])):
            counts = [
                sum(sweep[index][key] for sweep in threshold_rows)
                for key in ("true_positive", "false_positive", "false_negative", "true_negative")
            ]
            pooled_threshold_sweep.append(
                {
                    "threshold": threshold_rows[0][index]["threshold"],
                    **_metrics_from_counts(*counts),
                }
            )

    quality_rows = [row.get("quality_threshold_sweep", []) for row in records]
    quality_sweep = []
    if quality_rows and quality_rows[0]:
        for index, first in enumerate(quality_rows[0]):
            row_values = [values[index] for values in quality_rows]
            quality_sweep.append(
                {
                    "threshold": first["threshold"],
                    "candidate_generation_success_rate": float(
                        np.mean([value["candidate_exists"] for value in row_values])
                    ),
                    "candidate_selection_success_rate": float(
                        np.mean([value["selected_success"] for value in row_values])
                    ),
                }
            )
    return {
        "track_count": len(records),
        "metrics": {
            **aggregate,
            "onset_mae_sec": float(np.mean(errors)) if errors else None,
            "onset_error_p50_sec": float(np.percentile(errors, 50)) if errors else None,
            "onset_error_p90_sec": float(np.percentile(errors, 90)) if errors else None,
            "matched_onset_count": len(errors),
            "missed_onset_count": sum(row["onset_misses"] for row in records),
            "unmatched_predicted_onset_count": sum(
                row["unmatched_predicted_onsets"] for row in records
            ),
            "candidate_selection_success_rate": (
                float(np.mean(selected_values)) if selected_values else None
            ),
            "candidate_generation_success_rate": (
                float(np.mean(candidate_values)) if candidate_values else None
            ),
            "clip_boundary_accuracy": (
                float(np.mean(boundary_values)) if boundary_values else None
            ),
            "exact_six_second_clip_rate": (
                float(np.mean(duration_values)) if duration_values else None
            ),
            "mean_processing_time_sec": float(
                np.mean([row["processing_time_sec"] for row in records])
            ),
            "peak_rss_bytes": max(row["peak_rss_bytes"] for row in records),
            "raw_score_expected_calibration_error": pooled_ece,
            "raw_score_brier_score": pooled_brier,
            "singing_score_threshold_sweep": pooled_threshold_sweep,
            "candidate_quality_threshold_sweep": quality_sweep,
        },
    }


def _quality_threshold_sweep(
    candidates: list,
    expected_onsets: tuple[float, ...],
    tolerance_sec: float,
) -> list[dict]:
    thresholds = tuple(round(value / 100, 2) for value in range(30, 85, 5))
    results = []
    for threshold in thresholds:
        selected = next(
            (candidate for candidate in candidates if candidate.quality_score >= threshold),
            None,
        )
        selected_success = bool(
            selected is not None
            and expected_onsets
            and min(abs(selected.onset_sec - onset) for onset in expected_onsets)
            <= tolerance_sec
        )
        results.append(
            {
                "threshold": threshold,
                "candidate_exists": selected is not None,
                "selected_success": selected_success,
            }
        )
    return results


def evaluate_manifest(
    manifest_path: str | Path,
    *,
    singing_detector: SingingDetector,
    vocal_separator: VocalSeparator,
    frame_step_sec: float = 0.1,
    onset_tolerance_sec: float = 0.5,
) -> dict:
    tracks = load_manifest(manifest_path)
    if frame_step_sec <= 0 or onset_tolerance_sec <= 0:
        raise ValueError("Evaluation frame step and onset tolerance must be positive")
    if not tracks:
        return {
            "status": "no_tracks",
            "note": "No language or performance metrics were computed.",
            "languages": {},
            "baseline": {},
            "singing_detector": {},
            "track_results": [],
        }

    from app.segment_selector import SegmentSelector

    smart_engine = AudioEngine(
        singing_detector=singing_detector,
        vocal_separator=vocal_separator,
    )
    baseline_engine = AudioEngine()
    selector = SegmentSelector(smart_engine.detection_config)
    quality_sweep_selector = SegmentSelector(
        replace(smart_engine.detection_config, minimum_quality_score=0.0)
    )
    smart_rows: list[dict] = []
    baseline_rows: list[dict] = []

    for track in tracks:
        with PeakRssMonitor() as memory:
            started = time.perf_counter()
            analysis = smart_engine.analyze_vocal_segments(str(track.audio_file))
            selection = selector.select(
                analysis.detection,
                analysis.vocal_stem,
                analysis.sample_rate,
                instrumental_stem=analysis.instrumental_stem,
            )
            all_quality_candidates = list(
                quality_sweep_selector.select(
                    analysis.detection,
                    analysis.vocal_stem,
                    analysis.sample_rate,
                    instrumental_stem=analysis.instrumental_stem,
                ).valid_candidates
            )
            elapsed = time.perf_counter() - started
        if abs(analysis.duration_sec - track.duration_sec) > 0.05:
            raise ValueError(
                f"Annotated duration does not match decoded track {track.track_id}"
            )
        candidates = list(selection.valid_candidates)
        new_regions = [
            (region.start_sec, region.end_sec)
            for region in analysis.detection.regions
            if region.kind == "singing"
        ]
        new_onsets = [
            region.onset_sec
            for region in analysis.detection.regions
            if region.kind == "singing"
        ]
        selected = candidates[0] if candidates else None
        smart_rows.append(
            _record_metrics(
                track,
                new_regions,
                new_onsets,
                [candidate.onset_sec for candidate in candidates],
                (selected.clip_start_sec, selected.clip_end_sec) if selected else None,
                selected.onset_sec if selected else None,
                elapsed,
                memory.peak_bytes,
                (
                    analysis.detection.frame_times_sec,
                    analysis.detection.singing_scores,
                ),
                _quality_threshold_sweep(
                    all_quality_candidates,
                    (
                        (track.expected_clip_onset_sec,)
                        if track.expected_clip_onset_sec is not None
                        else track.vocal_onsets
                    ),
                    onset_tolerance_sec,
                ),
                frame_step_sec=frame_step_sec,
                onset_tolerance_sec=onset_tolerance_sec,
            )
        )

        with PeakRssMonitor() as baseline_memory:
            baseline_started = time.perf_counter()
            baseline_result = baseline_engine.analyze_and_find_best_clip(
                str(track.audio_file),
                f"eval-{track.track_id}",
            )
            baseline_elapsed = time.perf_counter() - baseline_started
        baseline_clips = (
            ([baseline_result.best_clip] if baseline_result.best_clip is not None else [])
            + baseline_result.alternatives
        )
        baseline_candidates = [(clip.start_sec, clip.end_sec) for clip in baseline_clips]
        baseline_selected = baseline_clips[0] if baseline_clips else None
        baseline_rows.append(
            _record_metrics(
                track,
                baseline_candidates,
                [start + 3.0 for start, _ in baseline_candidates],
                [start + 3.0 for start, _ in baseline_candidates],
                (
                    (baseline_selected.start_sec, baseline_selected.end_sec)
                    if baseline_selected
                    else None
                ),
                baseline_selected.start_sec + 3.0 if baseline_selected else None,
                baseline_elapsed,
                baseline_memory.peak_bytes,
                None,
                [],
                frame_step_sec=frame_step_sec,
                onset_tolerance_sec=onset_tolerance_sec,
            )
        )

    languages = sorted({track.language for track in tracks})
    splits = sorted({track.split for track in tracks})
    return {
        "status": "complete",
        "evaluation_protocol": {
            "split_unit": "complete song",
            "frame_step_sec": frame_step_sec,
            "onset_tolerance_sec": onset_tolerance_sec,
            "baseline_note": (
                "Legacy heuristic clip windows are treated as vocal activity; "
                "their onset is approximated by the eight-second clip center."
            ),
        },
        "languages": {
            language: {
                split: {
                    "singing_detector": _summarize(
                        [
                            row for row in smart_rows
                            if row["language"] == language and row["split"] == split
                        ]
                    ),
                    "baseline": _summarize(
                        [
                            row for row in baseline_rows
                            if row["language"] == language and row["split"] == split
                        ]
                    ),
                }
                for split in splits
            }
            for language in languages
        },
        "track_results": [
            {"singing_detector": smart, "baseline": baseline}
            for smart, baseline in zip(smart_rows, baseline_rows, strict=True)
        ],
    }


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", type=Path)
    parser.add_argument("--frame-step-sec", type=float, default=0.1)
    parser.add_argument("--onset-tolerance-sec", type=float, default=0.5)
    args = parser.parse_args()

    detector = SingingDetector.from_environment()
    if detector is None:
        raise SystemExit("Set ELEMUSIC_MODEL_DIR to a verified local Elemusic model directory")
    separator = VocalSeparator()
    result = evaluate_manifest(
        args.manifest,
        singing_detector=detector,
        vocal_separator=separator,
        frame_step_sec=args.frame_step_sec,
        onset_tolerance_sec=args.onset_tolerance_sec,
    )
    print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()
