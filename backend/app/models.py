"""
Data models for the Reverse Beat Audio API
"""

from typing import Optional

from pydantic import BaseModel, Field, model_validator


class ClipInfo(BaseModel):
    start_sec: float = Field(..., ge=0.0, allow_inf_nan=False, description="Clip start time in seconds")
    end_sec: float = Field(..., ge=0.0, allow_inf_nan=False, description="Clip end time in seconds")
    duration: float = Field(
        default=8.0,
        gt=0.0,
        allow_inf_nan=False,
        description="Clip duration in seconds",
    )
    confidence: float = Field(
        ...,
        ge=0.0,
        le=1.0,
        allow_inf_nan=False,
        description="Calibrated confidence; zero when only heuristic ranking is available",
    )
    vocal_energy: float = Field(
        ...,
        ge=0.0,
        allow_inf_nan=False,
        description="Mean vocal band RMS energy",
    )
    singing_score: Optional[float] = Field(
        None,
        ge=0.0,
        le=1.0,
        allow_inf_nan=False,
        description="Uncalibrated singing-model score; not a confidence probability",
    )
    quality_score: Optional[float] = Field(
        None,
        ge=0.0,
        le=1.0,
        allow_inf_nan=False,
        description="Uncalibrated candidate-ranking score; not a confidence probability",
    )
    quality_score_kind: Optional[str] = Field(
        None,
        description="Interpretation of quality_score when supplied",
    )

    @model_validator(mode="after")
    def validate_boundaries(self):
        if self.end_sec <= self.start_sec:
            raise ValueError("Clip end must be after its start")
        if abs((self.end_sec - self.start_sec) - self.duration) > 1e-3:
            raise ValueError("Clip timestamps do not match the declared duration")
        return self

    @property
    def timestamp_label(self) -> str:
        """Human readable: '1:23 – 1:29'"""
        def fmt(s):
            m = int(s) // 60
            sec = int(s) % 60
            return f"{m}:{sec:02d}"
        return f"{fmt(self.start_sec)} – {fmt(self.end_sec)}"


class AnalysisResult(BaseModel):
    job_id: str
    song_duration: float = Field(
        ...,
        gt=0.0,
        allow_inf_nan=False,
        description="Total song duration in seconds",
    )
    best_clip: Optional[ClipInfo] = Field(None, description="Recommended clip, when analysis succeeds")
    alternatives: list[ClipInfo] = Field(
        default_factory=list,
        description="Up to 3 alternative clip options"
    )
    analysis_successful: bool = Field(
        default=False,
        description="Whether analysis produced a reliable clip recommendation",
    )
    message: str = Field(default="Analysis complete")


class ReverseRequest(BaseModel):
    job_id: str
    start_sec: float = Field(..., ge=0.0)
    duration_sec: float = Field(default=8.0, ge=1.0, le=30.0)


class ProcessingStatus(BaseModel):
    job_id: str
    status: str  # "pending" | "processing" | "done" | "error"
    progress: float = Field(default=0.0, ge=0.0, le=1.0)
    error: Optional[str] = None


class HealthResponse(BaseModel):
    status: str
    version: str
    engine_ready: bool
