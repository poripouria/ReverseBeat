import json
from contextlib import nullcontext
from types import SimpleNamespace

import numpy as np
import pytest
import soundfile as sf

from app.audio_engine import AudioEngine
from app.evaluation import (
    _summarize,
    binary_metrics,
    evaluate_manifest,
    load_manifest,
    onset_errors,
)
from app.segment_selector import CandidateSelectionError, SegmentSelector
from app.singing_detector import (
    ClassifierPrediction,
    ElemusicSingingClassifier,
    SingingDetector,
    SingingModelIntegrityError,
    SingingModelUnavailableError,
)


class SyntheticClassifier:
    sample_rate = 16_000
    window_seconds = 3.0
    frame_count = 38
    model_name = "synthetic-test-classifier"
    model_version = "test"

    def __init__(self):
        self.calls = 0

    def predict(self, mix, vocal_stem):
        self.calls += 1
        frame_length = len(vocal_stem) // self.frame_count
        frame_scores = np.zeros((3, self.frame_count), dtype=np.float32)
        for frame in range(self.frame_count):
            chunk = vocal_stem[frame * frame_length : (frame + 1) * frame_length]
            if np.sqrt(np.mean(chunk**2)) > 0.02:
                frame_scores[:, frame] = (0.9, 0.1, 0.95)
        if frame_scores[2].any():
            return ClassifierPrediction(0.95, 0.1, 0.95, frame_scores)
        return ClassifierPrediction(0.05, 0.05, 0.05, frame_scores)


def _test_audio(duration=16.0, vocals=((2.0, 5.6), (8.0, 12.0))):
    sample_rate = 16_000
    time_axis = np.arange(round(duration * sample_rate), dtype=np.float32) / sample_rate
    accompaniment = 0.15 * np.sin(2 * np.pi * 330 * time_axis)
    vocal = np.zeros_like(time_axis)
    for start, end in vocals:
        active = (time_axis >= start) & (time_axis < end)
        vocal[active] = 0.08 * np.sin(2 * np.pi * 220 * time_axis[active])
    mix = accompaniment + vocal
    return mix.astype(np.float32), vocal.astype(np.float32), accompaniment.astype(np.float32), sample_rate


def _detection(audio, stem, sample_rate, config=None):
    classifier = SyntheticClassifier()
    detector = SingingDetector(classifier, config)
    result = detector.detect(audio, stem, sample_rate)
    return classifier, result


def test_detector_aggregates_overlapping_windows_and_refines_first_onset():
    mix, vocals, _, sample_rate = _test_audio()
    classifier, result = _detection(mix, vocals, sample_rate)

    singing = [region for region in result.regions if region.kind == "singing"]
    assert classifier.calls > 10
    assert len(singing) == 2
    assert singing[0].onset_sec == pytest.approx(2.0, abs=0.06)
    assert singing[1].onset_sec == pytest.approx(8.0, abs=0.06)
    assert result.metadata["model_scores_calibrated"] is False
    assert result.metadata["frame_resolution_seconds"] < 0.1


def test_instrumental_stem_does_not_create_singing_activity():
    mix, _, accompaniment, sample_rate = _test_audio(vocals=())
    _, result = _detection(mix, np.zeros_like(accompaniment), sample_rate)

    assert not result.regions
    assert not result.singing_activity.any()


def test_rhythmic_spoken_vocal_is_kept_separate_from_singing():
    class SpeechClassifier(SyntheticClassifier):
        def predict(self, mix, vocal_stem):
            base = super().predict(mix, vocal_stem)
            active = base.frame_scores[0] > 0
            scores = np.zeros_like(base.frame_scores)
            scores[0, active] = 0.95
            scores[1, active] = 0.9
            scores[2, active] = 0.1
            return ClassifierPrediction(
                0.95 if active.any() else 0.05,
                0.9 if active.any() else 0.05,
                0.1,
                scores,
            )

    mix, vocals, _, sample_rate = _test_audio(vocals=((2.0, 5.6),))
    result = SingingDetector(SpeechClassifier()).detect(mix, vocals, sample_rate)

    assert any(region.kind == "speech" for region in result.regions)
    assert not any(region.kind == "singing" for region in result.regions)


def test_selector_uses_earliest_valid_candidate_and_exact_boundary_clips():
    mix, vocals, accompaniment, sample_rate = _test_audio()
    _, detection = _detection(mix, vocals, sample_rate)
    selector = SegmentSelector()

    selected = selector.select(
        detection,
        vocals,
        sample_rate,
        instrumental_stem=accompaniment,
    )
    assert selected.selected is not None
    assert selected.selected.onset_sec == pytest.approx(2.0, abs=0.06)
    assert selected.selected.clip_start_sec == 0.0
    assert selected.selected.clip_end_sec == pytest.approx(8.0)
    assert selected.selected.duration_sec == 8.0
    assert len(selected.alternatives) == 1
    assert selected.alternatives[0].onset_sec == pytest.approx(8.0, abs=0.06)

    second = selector.select(
        detection,
        vocals,
        sample_rate,
        instrumental_stem=accompaniment,
        candidate_index=1,
    )
    assert second.selected == selected.alternatives[0]
    with pytest.raises(CandidateSelectionError, match="only 2"):
        selector.select(
            detection,
            vocals,
            sample_rate,
            instrumental_stem=accompaniment,
            candidate_index=2,
        )


def test_selector_rejects_short_songs_and_near_end_clip_remains_eight_seconds():
    mix, vocals, accompaniment, sample_rate = _test_audio(
        duration=16.0,
        vocals=((14.0, 15.8),),
    )
    _, detection = _detection(mix, vocals, sample_rate)
    selection = SegmentSelector().select(
        detection,
        vocals,
        sample_rate,
        instrumental_stem=accompaniment,
    )
    assert selection.selected is not None
    assert selection.selected.clip_start_sec == pytest.approx(8.0)
    assert selection.selected.clip_end_sec == pytest.approx(16.0)
    assert selection.selected.duration_sec == 8.0

    short_mix, short_vocals, short_instrumental, sample_rate = _test_audio(
        duration=5.9,
        vocals=((1.0, 4.0),),
    )
    _, short_detection = _detection(short_mix, short_vocals, sample_rate)
    short_selection = SegmentSelector().select(
        short_detection,
        short_vocals,
        sample_rate,
        instrumental_stem=short_instrumental,
    )
    assert short_selection.selected is None


def test_engine_preserves_api_shape_and_never_reports_uncalibrated_score_as_confidence(
    tmp_path,
):
    mix, vocals, accompaniment, sample_rate = _test_audio()
    audio_path = tmp_path / "song.wav"
    sf.write(audio_path, mix, sample_rate)

    class TestSeparator:
        def separate(self, path, config):
            return SimpleNamespace(
                vocals=vocals[None, :],
                instrumental=accompaniment[None, :],
                sample_rate=sample_rate,
            )

    detector = SingingDetector(SyntheticClassifier())
    engine = AudioEngine(singing_detector=detector, vocal_separator=TestSeparator())

    result = engine.analyze_and_find_best_clip(str(audio_path), "job")
    assert result.best_clip is not None
    assert result.best_clip.start_sec == pytest.approx(0.0)
    assert result.best_clip.end_sec == pytest.approx(8.0)
    assert result.best_clip.confidence == 0.0
    assert result.best_clip.singing_score is not None
    assert result.best_clip.quality_score is not None
    assert result.best_clip.quality_score_kind == "uncalibrated_heuristic_rank"
    assert result.analysis_successful is False
    assert len(result.alternatives) == 1

    retry = engine.analyze_and_find_best_clip(str(audio_path), "job", candidate_index=1)
    assert retry.best_clip is not None
    assert retry.best_clip.start_sec == pytest.approx(4.0, abs=0.06)


def test_model_loader_rejects_unverified_or_missing_local_weights(tmp_path):
    with pytest.raises(SingingModelUnavailableError):
        ElemusicSingingClassifier.load_local(tmp_path)

    (tmp_path / "model.safetensors").write_bytes(b"untrusted")
    (tmp_path / "config.json").write_text("{}", encoding="utf-8")
    with pytest.raises(SingingModelIntegrityError, match="SHA-256 mismatch"):
        ElemusicSingingClassifier.load_local(tmp_path)


def test_elemusic_adapter_passes_stem_before_mix_and_reads_frame_scores():
    class Tensor:
        def __init__(self, value):
            self.value = np.asarray(value)

        def __getitem__(self, item):
            return Tensor(self.value[item])

        def cpu(self):
            return self

        def numpy(self):
            return self.value

    class Torch:
        @staticmethod
        def inference_mode():
            return nullcontext()

        @staticmethod
        def sigmoid(tensor):
            return Tensor(1 / (1 + np.exp(-tensor.value)))

    expected = []

    def extractor(stem, mix):
        expected.extend([stem.copy(), mix.copy()])
        return object()

    class Model:
        def __call__(self, features, return_frames):
            assert return_frames
            return Tensor(np.zeros((1, 3))), Tensor(np.zeros((1, 3, 38)))

    classifier = ElemusicSingingClassifier(Model(), extractor, Torch, "test")
    mix = np.full(48_000, 0.1, dtype=np.float32)
    stem = np.full(48_000, 0.2, dtype=np.float32)
    result = classifier.predict(mix, stem)

    np.testing.assert_array_equal(expected[0][0], stem)
    np.testing.assert_array_equal(expected[1][0], mix)
    assert result.frame_scores.shape == (3, 38)
    assert result.singing_score == pytest.approx(0.5)


def test_evaluation_metrics_and_song_level_manifest_validation(tmp_path):
    metrics = binary_metrics(
        np.array([True, True, False, False]),
        np.array([True, False, True, False]),
    )
    assert metrics["precision"] == 0.5
    assert metrics["recall"] == 0.5
    assert metrics["f1"] == 0.5
    assert metrics["instrumental_false_positive_rate"] == 0.5
    assert onset_errors([1.0, 3.0], [1.1, 3.9], tolerance_sec=0.5) == pytest.approx([0.1])

    audio_path = tmp_path / "local_track.wav"
    audio_path.write_bytes(b"locally supplied fixture")
    manifest_path = tmp_path / "manifest.json"
    manifest = {
        "schema_version": 1,
        "tracks": [
            {
                "track_id": "fa-test-song",
                "audio_file": audio_path.name,
                "language": "fa",
                "split": "test",
                "duration_sec": 12.0,
                "vocal_regions": [{"start_sec": 2.0, "end_sec": 8.0}],
                "vocal_onsets_sec": [2.0],
                "style": "pop",
            }
        ],
    }
    manifest_path.write_text(json.dumps(manifest), encoding="utf-8")
    assert load_manifest(manifest_path)[0].language == "fa"

    manifest["tracks"].append(dict(manifest["tracks"][0], track_id="duplicate-song"))
    manifest_path.write_text(json.dumps(manifest), encoding="utf-8")
    with pytest.raises(ValueError, match="Audio file appears more than once"):
        load_manifest(manifest_path)


def test_song_level_aggregate_reports_defined_metrics_without_fake_values():
    row = {
        "frame_metrics": {
            "true_positive": 8,
            "false_positive": 2,
            "false_negative": 2,
            "true_negative": 8,
        },
        "calibration": None,
        "score_threshold_sweep": None,
        "quality_threshold_sweep": [],
        "onset_errors_sec": [0.1, 0.3],
        "onset_misses": 0,
        "unmatched_predicted_onsets": 0,
        "selected_candidate_success": True,
        "candidate_success": True,
        "clip_boundary_accurate": True,
        "clip_duration_accurate": True,
        "processing_time_sec": 1.25,
        "peak_rss_bytes": 1234,
    }
    result = _summarize([row])
    metrics = result["metrics"]
    assert result["track_count"] == 1
    assert metrics["precision"] == 0.8
    assert metrics["recall"] == 0.8
    assert metrics["f1"] == pytest.approx(0.8)
    assert metrics["onset_mae_sec"] == pytest.approx(0.2)
    assert metrics["mean_processing_time_sec"] == 1.25


def test_evaluation_runs_per_song_and_reports_validation_metrics(tmp_path):
    mix, vocals, accompaniment, sample_rate = _test_audio()
    audio_path = tmp_path / "persian-song.wav"
    sf.write(audio_path, mix, sample_rate)
    manifest_path = tmp_path / "manifest.json"
    manifest_path.write_text(
        json.dumps(
            {
                "schema_version": 1,
                "tracks": [
                    {
                        "track_id": "local-fa-track",
                        "audio_file": audio_path.name,
                        "language": "fa",
                        "split": "validation",
                        "duration_sec": 16.0,
                        "vocal_regions": [
                            {"start_sec": 2.0, "end_sec": 5.6},
                            {"start_sec": 8.0, "end_sec": 12.0},
                        ],
                        "vocal_onsets_sec": [2.0, 8.0],
                        "expected_clip_onset_sec": 2.0,
                    }
                ],
            }
        ),
        encoding="utf-8",
    )

    class TestSeparator:
        def separate(self, path, config):
            return SimpleNamespace(
                vocals=vocals[None, :],
                instrumental=accompaniment[None, :],
                sample_rate=sample_rate,
            )

    report = evaluate_manifest(
        manifest_path,
        singing_detector=SingingDetector(SyntheticClassifier()),
        vocal_separator=TestSeparator(),
    )

    assert report["status"] == "complete"
    result = report["languages"]["fa"]["validation"]
    assert result["singing_detector"]["track_count"] == 1
    metrics = result["singing_detector"]["metrics"]
    assert metrics["raw_score_brier_score"] is not None
    assert metrics["raw_score_expected_calibration_error"] is not None
    assert metrics["singing_score_threshold_sweep"]
    assert metrics["candidate_quality_threshold_sweep"]
    assert metrics["mean_processing_time_sec"] > 0
    assert metrics["peak_rss_bytes"] > 0
    assert result["baseline"]["metrics"]["mean_processing_time_sec"] > 0
