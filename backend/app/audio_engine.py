"""Audio decoding, heuristic clip ranking, exact clipping, and reversal."""

from dataclasses import dataclass
from fractions import Fraction
from pathlib import Path
from typing import Optional

import audioread
import librosa
import numpy as np
import soundfile as sf
from scipy.signal import butter, resample_poly, sosfilt

from app.candidate_scorer import SegmentCandidate
from app.detection_config import DetectionConfig
from app.models import AnalysisResult, ClipInfo
from app.segment_selector import CandidateSelectionError, SegmentSelector
from app.singing_detector import (
    SingingDetectionError,
    SingingDetector,
    SingingModelIntegrityError,
    SingingModelUnavailableError,
    VocalDetectionResult,
)


class AudioDecodeError(ValueError):
    """Raised when an uploaded file cannot be decoded as audio."""


class ClipBoundaryError(ValueError):
    """Raised when a requested clip is invalid or outside the decoded audio."""


def load_audio_file(
    path: str | Path,
    *,
    sample_rate: Optional[int] = None,
    mono: bool = False,
) -> tuple[np.ndarray, int]:
    """Decode an audio file into finite float32 samples without discarding channels."""
    audio_path = Path(path)
    if not audio_path.is_file() or audio_path.stat().st_size == 0:
        raise AudioDecodeError("Audio file is missing or empty")

    try:
        decoded, source_rate = librosa.load(
            str(audio_path),
            sr=None,
            mono=False,
            dtype=np.float32,
        )
    except (
        audioread.NoBackendError,
        EOFError,
        OSError,
        RuntimeError,
        ValueError,
        sf.LibsndfileError,
    ) as exc:
        raise AudioDecodeError(f"Could not decode audio file: {exc}") from exc

    decoded = np.asarray(decoded, dtype=np.float32)
    if decoded.ndim == 1:
        decoded = decoded[np.newaxis, :]
    if decoded.ndim != 2:
        raise AudioDecodeError("Decoded audio has an unsupported channel layout")
    if decoded.shape[1] == 0 or not np.isfinite(decoded).all():
        raise AudioDecodeError("Decoded audio is empty or contains non-finite samples")

    decoded_rate = int(source_rate)
    if sample_rate is not None:
        if sample_rate <= 0:
            raise ValueError("Target sample rate must be positive")
        if sample_rate != decoded_rate:
            source_frames = decoded.shape[1]
            ratio = Fraction(sample_rate, decoded_rate)
            decoded = resample_poly(
                decoded,
                up=ratio.numerator,
                down=ratio.denominator,
                axis=-1,
            ).astype(np.float32, copy=False)
            expected_frames = round(source_frames * sample_rate / decoded_rate)
            decoded = _fit_sample_count(decoded, expected_frames)
            decoded_rate = sample_rate

    if mono:
        decoded = decoded.mean(axis=0, dtype=np.float32)
    return decoded, decoded_rate


def _fit_sample_count(samples: np.ndarray, sample_count: int) -> np.ndarray:
    if samples.shape[-1] == sample_count:
        return samples
    if samples.shape[-1] > sample_count:
        return samples[..., :sample_count]
    return np.pad(samples, [(0, 0)] * (samples.ndim - 1) + [(0, sample_count - samples.shape[-1])])


@dataclass
class VocalWindow:
    start_sec: float
    end_sec: float
    score: float
    rms_energy: float
    spectral_centroid: float
    zcr: float


@dataclass(frozen=True)
class SmartAudioAnalysis:
    mix: np.ndarray
    sample_rate: int
    duration_sec: float
    vocal_stem: np.ndarray
    instrumental_stem: Optional[np.ndarray]
    detection: VocalDetectionResult


class AudioEngine:
    CLIP_DURATION = 8.0
    MIN_SKIP_INTRO = 15.0
    MAX_SONG_POSITION = 0.75
    VOCAL_FREQ_LOW = 80.0
    VOCAL_FREQ_HIGH = 3500.0
    SAMPLE_RATE = 22050
    HOP_LENGTH = 512
    N_FFT = 2048
    VOCAL_ENERGY_RATIO = 0.35
    MIN_RMS_PERCENTILE = 40

    def __init__(
        self,
        singing_detector: SingingDetector | None = None,
        vocal_separator=None,
        detection_config: DetectionConfig | None = None,
    ) -> None:
        self.singing_detector = singing_detector
        self.vocal_separator = vocal_separator
        self.detection_config = detection_config or DetectionConfig()
        self.segment_selector = SegmentSelector(self.detection_config)

    def analyze_and_find_best_clip(
        self,
        audio_path: str,
        job_id: str,
        candidate_index: int = 0,
    ) -> AnalysisResult:
        if self.singing_detector is not None and self.vocal_separator is not None:
            return self._analyze_with_singing_detector(
                audio_path,
                job_id,
                candidate_index,
            )
        if candidate_index != 0:
            raise CandidateSelectionError(
                "Alternative selection requires the singing detector to be configured"
            )

        y, sr = self._load_audio(audio_path)
        duration = y.size / sr
        if duration < self.CLIP_DURATION:
            return AnalysisResult(
                job_id=job_id,
                song_duration=round(duration, 2),
                best_clip=None,
                alternatives=[],
                analysis_successful=False,
                message="Audio is shorter than the required eight-second clip.",
            )

        windows = self._find_vocal_windows(y, sr, duration)
        if not windows:
            return AnalysisResult(
                job_id=job_id,
                song_duration=round(duration, 2),
                best_clip=None,
                alternatives=[],
                analysis_successful=False,
                message="No reliable vocal candidate was found; select a clip manually.",
            )

        def as_clip(window: VocalWindow) -> ClipInfo:
            return ClipInfo(
                start_sec=round(window.start_sec, 6),
                end_sec=round(window.end_sec, 6),
                duration=self.CLIP_DURATION,
                confidence=0.0,
                vocal_energy=round(window.rms_energy, 6),
            )

        return AnalysisResult(
            job_id=job_id,
            song_duration=round(duration, 2),
            best_clip=as_clip(windows[0]),
            alternatives=[as_clip(window) for window in windows[1:4]],
            analysis_successful=False,
            message="Heuristic ranking is not calibrated; manual selection is required.",
        )

    def analyze_vocal_segments(self, audio_path: str) -> SmartAudioAnalysis:
        """Run separation and model detection once, returning timestamped activity."""
        if self.singing_detector is None or self.vocal_separator is None:
            raise SingingModelUnavailableError(
                "Configure ELEMUSIC_MODEL_DIR and SCNET_MODEL_PATH to run singing analysis"
            )

        from app.vocal_separator import SeparationConfig

        mix, sample_rate = load_audio_file(audio_path, mono=False)
        separation = self.vocal_separator.separate(
            audio_path,
            SeparationConfig(include_instrumental=True),
        )
        if separation.sample_rate != sample_rate:
            raise SingingDetectionError(
                "Separated vocal stem sample rate does not match the original audio"
            )
        if separation.vocals.shape[-1] != mix.shape[-1]:
            raise SingingDetectionError(
                "Separated vocal stem duration does not match the original audio"
            )
        detection = self.singing_detector.detect(mix, separation.vocals, sample_rate)
        return SmartAudioAnalysis(
            mix=mix,
            sample_rate=sample_rate,
            duration_sec=mix.shape[-1] / sample_rate,
            vocal_stem=separation.vocals,
            instrumental_stem=separation.instrumental,
            detection=detection,
        )

    def _analyze_with_singing_detector(
        self,
        audio_path: str,
        job_id: str,
        candidate_index: int,
    ) -> AnalysisResult:
        analysis = self.analyze_vocal_segments(audio_path)
        duration = analysis.duration_sec
        if duration < self.CLIP_DURATION:
            return AnalysisResult(
                job_id=job_id,
                song_duration=round(duration, 2),
                best_clip=None,
                alternatives=[],
                analysis_successful=False,
                message="Audio is shorter than the required eight-second clip.",
            )

        selection = self.segment_selector.select(
            analysis.detection,
            analysis.vocal_stem,
            analysis.sample_rate,
            instrumental_stem=analysis.instrumental_stem,
            candidate_index=candidate_index,
        )
        if selection.selected is None:
            return AnalysisResult(
                job_id=job_id,
                song_duration=round(duration, 2),
                best_clip=None,
                alternatives=[],
                analysis_successful=False,
                message="No vocal candidate met the configured quality requirements.",
            )

        def as_clip(candidate: SegmentCandidate) -> ClipInfo:
            return ClipInfo(
                start_sec=candidate.clip_start_sec,
                end_sec=candidate.clip_end_sec,
                duration=candidate.duration_sec,
                confidence=0.0,
                vocal_energy=candidate.vocal_rms,
                singing_score=candidate.singing_score,
                quality_score=candidate.quality_score,
                quality_score_kind="uncalibrated_heuristic_rank",
            )

        return AnalysisResult(
            job_id=job_id,
            song_duration=round(duration, 2),
            best_clip=as_clip(selection.selected),
            alternatives=[as_clip(candidate) for candidate in selection.alternatives],
            analysis_successful=False,
            message=(
                "A singing candidate was selected, but model scores are uncalibrated; "
                "manual confirmation is required."
            ),
        )

    def clip_and_reverse(
        self,
        input_path: str,
        output_path: str,
        start_sec: float = 0.0,
        duration_sec: float = 8.0,
    ) -> tuple[int, int, int]:
        """Write the reversed clip; return its sample rate and [start, end) sample bounds."""
        y, sr = load_audio_file(input_path, mono=False)
        clip = self._extract_samples(y, sr, start_sec, duration_sec)
        start_sample = round(start_sec * sr)
        end_sample = start_sample + clip.shape[-1]
        reversed_clip = self._normalize(np.flip(clip, axis=-1).copy())
        self._write_wav(output_path, reversed_clip, sr)
        return sr, start_sample, end_sample

    def simple_reverse(self, input_path: str, output_path: str) -> None:
        y, sr = load_audio_file(input_path, mono=False)
        reversed_audio = self._normalize(np.flip(y, axis=-1).copy())
        self._write_wav(output_path, reversed_audio, sr)

    def _find_vocal_windows(
        self,
        y: np.ndarray,
        sr: int,
        duration: float,
    ) -> list[VocalWindow]:
        clip_samples = round(self.CLIP_DURATION * sr)
        if y.size < clip_samples:
            return []

        rms = librosa.feature.rms(y=y, hop_length=self.HOP_LENGTH)[0]
        zcr = librosa.feature.zero_crossing_rate(y, hop_length=self.HOP_LENGTH)[0]
        centroid = librosa.feature.spectral_centroid(
            y=y,
            sr=sr,
            hop_length=self.HOP_LENGTH,
            n_fft=self.N_FFT,
        )[0]
        high_hz = min(self.VOCAL_FREQ_HIGH, sr * 0.49)
        if high_hz <= self.VOCAL_FREQ_LOW:
            return []
        bandpass = butter(
            4,
            [self.VOCAL_FREQ_LOW, high_hz],
            fs=sr,
            btype="bandpass",
            output="sos",
        )
        rms_voice = librosa.feature.rms(
            y=sosfilt(bandpass, y),
            hop_length=self.HOP_LENGTH,
        )[0]
        vocal_ratio = rms_voice / np.maximum(rms, np.finfo(np.float32).eps)

        if not all(np.isfinite(features).all() for features in (rms, zcr, centroid, vocal_ratio)):
            return []

        search_start_frame = round(max(self.MIN_SKIP_INTRO, duration * 0.08) * sr)
        max_start_frame = y.size - clip_samples
        search_end_frame = min(max_start_frame, round(duration * self.MAX_SONG_POSITION * sr))
        if search_start_frame > search_end_frame:
            return []
        rms_threshold = float(np.percentile(rms, self.MIN_RMS_PERCENTILE))
        if not np.isfinite(rms_threshold) or rms_threshold <= 0:
            return []

        windows: list[VocalWindow] = []
        stride_samples = sr
        start_frame = search_start_frame
        starts = list(range(start_frame, search_end_frame + 1, stride_samples))
        if not starts or starts[-1] != search_end_frame:
            starts.append(search_end_frame)

        for sample_start in starts:
            first_feature = max(0, sample_start // self.HOP_LENGTH)
            last_feature = min(
                len(rms),
                (sample_start + clip_samples + self.HOP_LENGTH - 1) // self.HOP_LENGTH + 1,
            )
            if last_feature <= first_feature:
                continue
            window_rms = float(np.mean(rms[first_feature:last_feature]))
            window_zcr = float(np.mean(zcr[first_feature:last_feature]))
            window_centroid = float(np.mean(centroid[first_feature:last_feature]))
            window_vocal_ratio = float(np.mean(vocal_ratio[first_feature:last_feature]))
            if not all(
                np.isfinite(value)
                for value in (window_rms, window_zcr, window_centroid, window_vocal_ratio)
            ):
                continue

            score = self._score_window(
                rms=window_rms,
                rms_threshold=rms_threshold,
                vocal_ratio=window_vocal_ratio,
                zcr=window_zcr,
                centroid=window_centroid,
                position=(sample_start / sr) / duration,
            )
            if score > 0.0:
                start_sec = sample_start / sr
                windows.append(
                    VocalWindow(
                        start_sec=start_sec,
                        end_sec=start_sec + self.CLIP_DURATION,
                        score=score,
                        rms_energy=window_rms,
                        spectral_centroid=window_centroid,
                        zcr=window_zcr,
                    )
                )

        windows.sort(key=lambda window: window.score, reverse=True)
        return self._deduplicate_windows(windows, min_gap=8.0)

    def _score_window(
        self,
        rms: float,
        rms_threshold: float,
        vocal_ratio: float,
        zcr: float,
        centroid: float,
        position: float,
    ) -> float:
        if not all(
            np.isfinite(value)
            for value in (rms, rms_threshold, vocal_ratio, zcr, centroid, position)
        ):
            return 0.0
        if rms < rms_threshold * 0.7 or vocal_ratio < self.VOCAL_ENERGY_RATIO or zcr > 0.20:
            return 0.0

        loudness_score = min(rms / max(rms_threshold * 2, 1e-8), 1.0)
        vocal_score = min(vocal_ratio / 0.65, 1.0)
        centroid_norm = centroid / self.SAMPLE_RATE * 2
        centroid_score = max(0.0, min(1.0 - abs(centroid_norm - 0.15) * 3, 1.0))
        if position < 0.15:
            position_score = 0.5
        elif position <= 0.70:
            position_score = 1.0
        else:
            position_score = 0.7

        score = (
            0.30 * loudness_score
            + 0.35 * vocal_score
            + 0.20 * centroid_score
            + 0.15 * position_score
        )
        return float(score) if np.isfinite(score) else 0.0

    @staticmethod
    def _deduplicate_windows(
        windows: list[VocalWindow],
        min_gap: float = 8.0,
    ) -> list[VocalWindow]:
        result: list[VocalWindow] = []
        for window in windows:
            if all(abs(window.start_sec - chosen.start_sec) >= min_gap for chosen in result):
                result.append(window)
        return result

    def _load_audio(self, path: str) -> tuple[np.ndarray, int]:
        mono_audio, sr = load_audio_file(
            path,
            sample_rate=self.SAMPLE_RATE,
            mono=True,
        )
        return mono_audio, sr

    @staticmethod
    def _extract_samples(
        audio: np.ndarray,
        sample_rate: int,
        start_sec: float,
        duration_sec: float,
    ) -> np.ndarray:
        if not np.isfinite(start_sec) or start_sec < 0:
            raise ClipBoundaryError("Clip start must be finite and non-negative")
        if not np.isfinite(duration_sec) or duration_sec <= 0:
            raise ClipBoundaryError("Clip duration must be finite and positive")
        start_sample = round(start_sec * sample_rate)
        sample_count = round(duration_sec * sample_rate)
        if sample_count <= 0:
            raise ClipBoundaryError("Clip duration is shorter than one sample")
        end_sample = start_sample + sample_count
        if end_sample > audio.shape[-1]:
            raise ClipBoundaryError(
                f"Requested clip ends at sample {end_sample}, "
                f"but audio contains {audio.shape[-1]} samples"
            )
        return audio[..., start_sample:end_sample]

    @staticmethod
    def _write_wav(path: str, audio: np.ndarray, sample_rate: int) -> None:
        if audio.size == 0 or not np.isfinite(audio).all():
            raise ValueError("Cannot write empty or non-finite audio")
        frames_first = audio.T if audio.ndim == 2 else audio
        sf.write(path, frames_first, sample_rate, subtype="PCM_16", format="WAV")

    @staticmethod
    def _normalize(audio: np.ndarray, target_db: float = -3.0) -> np.ndarray:
        if audio.size == 0 or not np.isfinite(audio).all():
            raise ValueError("Cannot normalize empty or non-finite audio")
        peak = float(np.max(np.abs(audio)))
        if peak < 1e-8:
            return audio
        target_peak = 10 ** (target_db / 20.0)
        return (audio * (target_peak / peak)).astype(np.float32, copy=False)
