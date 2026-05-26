"""
AudioEngine — Smart vocal detection and audio processing core.

Uses a multi-stage pipeline:
1. Load audio with librosa (handles MP3/WAV/AAC via ffmpeg)
2. Compute spectral features (RMS energy, spectral centroid, MFCCs)
3. Voice Activity Detection using energy thresholding + zero-crossing rate
4. Score each candidate window: clarity, energy, position in song
5. Pick the best 6-second window
6. Extract, reverse, and export
"""

import numpy as np
import librosa
import soundfile as sf
from pathlib import Path
from dataclasses import dataclass
from typing import Optional
import warnings

warnings.filterwarnings("ignore")

from app.models import AnalysisResult, ClipInfo


@dataclass
class VocalWindow:
    start_sec: float
    end_sec: float
    score: float
    rms_energy: float
    spectral_centroid: float
    zcr: float


class AudioEngine:
    # ── Constants ──────────────────────────────────────────────────
    CLIP_DURATION = 6.0          # target clip length in seconds
    MIN_SKIP_INTRO = 15.0        # skip at least the first 15s (intro)
    MAX_SONG_POSITION = 0.75     # don't use the last 25% (outro)
    VOCAL_FREQ_LOW = 80.0        # human voice lower bound (Hz)
    VOCAL_FREQ_HIGH = 3500.0     # human voice upper bound (Hz)
    SAMPLE_RATE = 22050          # librosa default SR
    HOP_LENGTH = 512
    N_FFT = 2048

    # Voice-band energy ratio thresholds
    VOCAL_ENERGY_RATIO = 0.35    # at least 35% energy must be in voice band
    MIN_RMS_PERCENTILE = 40      # minimum loudness percentile to be considered

    def __init__(self):
        self._cache: dict = {}

    # ──────────────────────────────────────────────────────────────
    # PUBLIC API
    # ──────────────────────────────────────────────────────────────

    def analyze_and_find_best_clip(
        self,
        audio_path: str,
        job_id: str,
    ) -> AnalysisResult:
        """
        Full pipeline: load → analyze → find best clip → return metadata.
        Does NOT modify the file on disk.
        """
        y, sr = self._load_audio(audio_path)
        duration = librosa.get_duration(y=y, sr=sr)

        windows = self._find_vocal_windows(y, sr, duration)

        if not windows:
            # Fallback: use the middle of the song
            mid = duration / 2
            fallback_start = max(MIN_SKIP_INTRO, mid - 3.0)
            best = VocalWindow(
                start_sec=fallback_start,
                end_sec=fallback_start + self.CLIP_DURATION,
                score=0.3,
                rms_energy=0.0,
                spectral_centroid=0.0,
                zcr=0.0,
            )
        else:
            best = windows[0]

        return AnalysisResult(
            job_id=job_id,
            song_duration=round(duration, 2),
            best_clip=ClipInfo(
                start_sec=round(best.start_sec, 2),
                end_sec=round(best.end_sec, 2),
                duration=self.CLIP_DURATION,
                confidence=round(best.score, 3),
                vocal_energy=round(best.rms_energy, 4),
            ),
            alternatives=[
                ClipInfo(
                    start_sec=round(w.start_sec, 2),
                    end_sec=round(w.end_sec, 2),
                    duration=self.CLIP_DURATION,
                    confidence=round(w.score, 3),
                    vocal_energy=round(w.rms_energy, 4),
                )
                for w in windows[1:4]
            ],
        )

    def clip_and_reverse(
        self,
        input_path: str,
        output_path: str,
        start_sec: float = 0.0,
        duration_sec: float = 6.0,
    ) -> None:
        """Extract clip and reverse it. Output is a normalized WAV."""
        y, sr = self._load_audio(input_path)

        start_sample = int(start_sec * sr)
        end_sample = int((start_sec + duration_sec) * sr)
        clip = y[start_sample:end_sample]

        # Reverse the waveform
        reversed_clip = clip[::-1].copy()

        # Normalize to prevent clipping
        reversed_clip = self._normalize(reversed_clip)

        sf.write(output_path, reversed_clip, sr, subtype="PCM_16")

    def simple_reverse(self, input_path: str, output_path: str) -> None:
        """Reverse an audio file without any smart processing."""
        y, sr = self._load_audio(input_path)
        reversed_y = y[::-1].copy()
        reversed_y = self._normalize(reversed_y)
        sf.write(output_path, reversed_y, sr, subtype="PCM_16")

    # ──────────────────────────────────────────────────────────────
    # VOCAL DETECTION PIPELINE
    # ──────────────────────────────────────────────────────────────

    def _find_vocal_windows(
        self,
        y: np.ndarray,
        sr: int,
        duration: float,
    ) -> list[VocalWindow]:
        """
        Slide a 6-second window through the song and score each position.
        Returns windows sorted by score descending.
        """
        # ── 1. Pre-compute frame-level features ────────────────────
        rms = librosa.feature.rms(y=y, hop_length=self.HOP_LENGTH)[0]
        zcr = librosa.feature.zero_crossing_rate(y, hop_length=self.HOP_LENGTH)[0]
        spectral_centroid = librosa.feature.spectral_centroid(
            y=y, sr=sr, hop_length=self.HOP_LENGTH
        )[0]

        # Bandpass filter to isolate voice frequencies
        y_voiced = self._bandpass(y, sr, self.VOCAL_FREQ_LOW, self.VOCAL_FREQ_HIGH)
        rms_voiced = librosa.feature.rms(y=y_voiced, hop_length=self.HOP_LENGTH)[0]

        # Energy ratio: voiced_band / total
        total_rms = rms + 1e-8
        vocal_ratio = rms_voiced / total_rms

        # ── 2. Define search bounds ─────────────────────────────────
        search_start = max(self.MIN_SKIP_INTRO, duration * 0.08)
        search_end = duration * self.MAX_SONG_POSITION
        stride = 1.0  # slide by 1 second at a time

        frames_per_sec = sr / self.HOP_LENGTH
        rms_threshold = np.percentile(rms, self.MIN_RMS_PERCENTILE)

        # ── 3. Score each window ────────────────────────────────────
        windows = []
        t = search_start

        while t + self.CLIP_DURATION <= search_end:
            f_start = int(t * frames_per_sec)
            f_end = int((t + self.CLIP_DURATION) * frames_per_sec)
            f_end = min(f_end, len(rms))

            if f_end <= f_start:
                break

            window_rms = float(np.mean(rms[f_start:f_end]))
            window_zcr = float(np.mean(zcr[f_start:f_end]))
            window_centroid = float(np.mean(spectral_centroid[f_start:f_end]))
            window_vocal_ratio = float(np.mean(vocal_ratio[f_start:f_end]))

            score = self._score_window(
                rms=window_rms,
                rms_threshold=float(rms_threshold),
                vocal_ratio=window_vocal_ratio,
                zcr=window_zcr,
                centroid=window_centroid,
                position=t / duration,
            )

            if score > 0.0:
                windows.append(
                    VocalWindow(
                        start_sec=t,
                        end_sec=t + self.CLIP_DURATION,
                        score=score,
                        rms_energy=window_rms,
                        spectral_centroid=window_centroid,
                        zcr=window_zcr,
                    )
                )
            t += stride

        # ── 4. Sort and de-duplicate (min 8s apart) ─────────────────
        windows.sort(key=lambda w: w.score, reverse=True)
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
        """
        Score a window based on multiple vocal characteristics.
        Returns 0.0–1.0 (0.0 = skip this window).
        """
        # ── Hard gates ──────────────────────────────────────────────
        if rms < rms_threshold * 0.7:
            return 0.0  # Too quiet — likely silence or very soft

        if vocal_ratio < self.VOCAL_ENERGY_RATIO:
            return 0.0  # Dominated by instruments, not vocals

        # ── ZCR gate: pure percussion has very high ZCR ─────────────
        # Vocals typically 0.02 – 0.15 ZCR
        if zcr > 0.20:
            return 0.0  # Likely pure drums/percussion

        # ── Scoring components ───────────────────────────────────────
        # 1. Loudness (want clear, not too quiet, not maxed out)
        loudness_score = min(rms / (rms_threshold * 2), 1.0)

        # 2. Vocal frequency ratio (more voice = better)
        vocal_score = min(vocal_ratio / 0.65, 1.0)

        # 3. Spectral centroid (voice is 200–2500 Hz range)
        # Penalize if centroid is too high (cymbals/hi-hats) or too low (bass)
        centroid_norm = centroid / self.SAMPLE_RATE * 2
        centroid_score = 1.0 - abs(centroid_norm - 0.15) * 3
        centroid_score = max(0.0, min(centroid_score, 1.0))

        # 4. Position preference: prefer verse/chorus, not intro or outro
        if position < 0.15:
            position_score = 0.5  # Still intro-ish
        elif 0.15 <= position <= 0.70:
            position_score = 1.0  # Prime territory
        else:
            position_score = 0.7  # Late in song

        # ── Weighted combination ─────────────────────────────────────
        score = (
            0.30 * loudness_score
            + 0.35 * vocal_score
            + 0.20 * centroid_score
            + 0.15 * position_score
        )
        return round(score, 4)

    def _deduplicate_windows(
        self,
        windows: list[VocalWindow],
        min_gap: float = 8.0,
    ) -> list[VocalWindow]:
        """Remove overlapping windows, keeping the highest-scored ones."""
        result = []
        for w in windows:
            too_close = any(
                abs(w.start_sec - r.start_sec) < min_gap for r in result
            )
            if not too_close:
                result.append(w)
        return result

    # ──────────────────────────────────────────────────────────────
    # SIGNAL PROCESSING UTILITIES
    # ──────────────────────────────────────────────────────────────

    def _load_audio(self, path: str) -> tuple[np.ndarray, int]:
        """Load audio file, converting to mono float32."""
        y, sr = librosa.load(path, sr=self.SAMPLE_RATE, mono=True)
        return y, sr

    def _bandpass(
        self,
        y: np.ndarray,
        sr: int,
        low_hz: float,
        high_hz: float,
    ) -> np.ndarray:
        """
        Simple bandpass filter using FFT zeroing.
        Keeps only frequencies between low_hz and high_hz.
        """
        fft = np.fft.rfft(y)
        freqs = np.fft.rfftfreq(len(y), d=1.0 / sr)

        mask = (freqs >= low_hz) & (freqs <= high_hz)
        fft_filtered = fft * mask
        return np.fft.irfft(fft_filtered, n=len(y))

    def _normalize(self, y: np.ndarray, target_db: float = -3.0) -> np.ndarray:
        """Normalize audio to target peak dB level."""
        peak = np.max(np.abs(y))
        if peak < 1e-8:
            return y
        target_peak = 10 ** (target_db / 20.0)
        return y * (target_peak / peak)
