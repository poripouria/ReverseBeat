"""Refine model-frame activity boundaries using the separated vocal stem."""

from __future__ import annotations

import numpy as np

from app.detection_config import DetectionConfig


class VocalOnsetRefiner:
    """Use vocal-stem energy, spectral flux, and model scores for onset timing."""

    FRAME_SEC = 0.02
    HOP_SEC = 0.01

    def __init__(self, config: DetectionConfig) -> None:
        self.config = config

    def refine(
        self,
        *,
        coarse_start_sec: float,
        region_end_sec: float,
        frame_times_sec: np.ndarray,
        singing_scores: np.ndarray,
        vocal_stem: np.ndarray,
        sample_rate: int,
        score_threshold: float,
    ) -> float:
        duration_sec = vocal_stem.size / sample_rate
        search_start = max(0.0, coarse_start_sec - self.config.onset_search_before_sec)
        search_end = min(
            duration_sec,
            region_end_sec,
            coarse_start_sec + self.config.onset_search_after_sec,
        )
        start_sample = int(round(search_start * sample_rate))
        end_sample = int(round(search_end * sample_rate))
        signal = vocal_stem[start_sample:end_sample]
        frame_length = max(2, int(round(self.FRAME_SEC * sample_rate)))
        hop_length = max(1, int(round(self.HOP_SEC * sample_rate)))
        if signal.size < frame_length:
            return coarse_start_sec

        frames = np.lib.stride_tricks.sliding_window_view(signal, frame_length)[::hop_length]
        frame_starts = start_sample + np.arange(len(frames)) * hop_length
        times = (frame_starts + frame_length / 2) / sample_rate
        rms = np.sqrt(np.mean(np.square(frames, dtype=np.float64), axis=1))

        window = np.hanning(frame_length).astype(np.float32)
        magnitudes = np.abs(np.fft.rfft(frames * window, n=512, axis=1))
        flux = np.maximum(np.diff(magnitudes, axis=0, prepend=magnitudes[:1]), 0.0).sum(axis=1)
        flux_scale = float(np.percentile(flux, 95)) if flux.size else 0.0
        normalized_flux = np.clip(flux / max(flux_scale, 1e-12), 0.0, 1.0)

        prior = rms[times < coarse_start_sec - self.HOP_SEC]
        noise_floor = float(np.median(prior)) if prior.size else float(np.percentile(rms, 10))
        peak = float(np.max(rms))
        energy_threshold = max(noise_floor * 1.8, peak * 0.03, 1e-8)
        normalized_energy = np.clip(
            (rms - noise_floor) / max(peak - noise_floor, 1e-8),
            0.0,
            1.0,
        )
        model_scores = np.interp(times, frame_times_sec, singing_scores)
        gated = model_scores >= score_threshold * 0.5
        active_energy = rms >= energy_threshold

        strength = (
            0.65 * normalized_energy
            + 0.20 * normalized_flux
            + 0.15 * np.clip(model_scores, 0.0, 1.0)
        )
        candidates = np.flatnonzero(gated & active_energy & (strength >= 0.5))
        if not candidates.size:
            candidates = np.flatnonzero(gated & active_energy)
        if not candidates.size:
            return coarse_start_sec

        candidate_time = float(times[candidates[0]])
        return min(max(candidate_time, search_start), region_end_sec)
