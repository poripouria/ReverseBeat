"""
Data models for the Reverse Beat Audio API
"""

from pydantic import BaseModel, Field
from typing import Optional


class ClipInfo(BaseModel):
    start_sec: float = Field(..., description="Clip start time in seconds")
    end_sec: float = Field(..., description="Clip end time in seconds")
    duration: float = Field(default=6.0, description="Clip duration in seconds")
    confidence: float = Field(..., ge=0.0, le=1.0, description="Vocal detection confidence")
    vocal_energy: float = Field(..., description="Mean vocal band RMS energy")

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
    song_duration: float = Field(..., description="Total song duration in seconds")
    best_clip: ClipInfo = Field(..., description="Best recommended clip")
    alternatives: list[ClipInfo] = Field(
        default_factory=list,
        description="Up to 3 alternative clip options"
    )
    message: str = Field(default="Analysis complete")


class ReverseRequest(BaseModel):
    job_id: str
    start_sec: float = Field(..., ge=0.0)
    duration_sec: float = Field(default=6.0, ge=1.0, le=30.0)


class ProcessingStatus(BaseModel):
    job_id: str
    status: str  # "pending" | "processing" | "done" | "error"
    progress: float = Field(default=0.0, ge=0.0, le=1.0)
    error: Optional[str] = None


class HealthResponse(BaseModel):
    status: str
    version: str
    engine_ready: bool
