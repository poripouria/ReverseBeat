"""
Reverse Beat — Python Audio Processing Backend
FastAPI server for smart vocal detection, clip selection, and audio reversal
"""

from fastapi import FastAPI, File, UploadFile, HTTPException, BackgroundTasks
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse
import uvicorn
import tempfile
import os
import uuid
from pathlib import Path

from app.audio_engine import AudioEngine
from app.models import (
    AnalysisResult,
    ClipInfo,
    ProcessingStatus,
    ReverseRequest,
    HealthResponse,
)

APP_VERSION = "1.1.0"

app = FastAPI(
    title="Reverse Beat Audio API",
    description="Smart audio processing for the Reverse Beat party game",
    version=APP_VERSION,
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)

engine = AudioEngine()

# Temp directory for processed files
TEMP_DIR = Path(tempfile.gettempdir()) / "reverse_beat"
TEMP_DIR.mkdir(exist_ok=True)


@app.get("/health", response_model=HealthResponse)
async def health_check():
    """Check if the backend is running and ready"""
    return HealthResponse(status="ok", version=APP_VERSION, engine_ready=True)


@app.post("/analyze", response_model=AnalysisResult)
async def analyze_song(file: UploadFile = File(...)):
    """
    Analyze a song file and find the best 6-second vocal clip.
    
    Steps:
    1. Load and decode audio (MP3/WAV/AAC)
    2. Detect vocal activity using energy + spectral features
    3. Skip the intro instrumental section
    4. Find the clearest, most recognizable vocal moment
    5. Return timestamp and confidence score
    """
    # Validate file type
    allowed = {".mp3", ".wav", ".aac", ".m4a", ".ogg", ".flac"}
    ext = Path(file.filename or "").suffix.lower()
    if ext not in allowed:
        raise HTTPException(400, f"Unsupported format: {ext}. Use: {', '.join(allowed)}")

    # Save uploaded file temporarily
    job_id = str(uuid.uuid4())[:8]
    input_path = TEMP_DIR / f"input_{job_id}{ext}"

    try:
        content = await file.read()
        input_path.write_bytes(content)

        # Run analysis
        result = engine.analyze_and_find_best_clip(str(input_path), job_id)
        return result

    except Exception as e:
        raise HTTPException(500, f"Analysis failed: {str(e)}")
    finally:
        if input_path.exists():
            os.unlink(input_path)


@app.post("/clip-and-reverse")
async def clip_and_reverse(
    file: UploadFile = File(...),
    start_sec: float = 0.0,
    duration_sec: float = 6.0,
):
    """
    Extract a specific clip from a song and reverse it.
    Returns the reversed audio file.
    """
    ext = Path(file.filename or "").suffix.lower()
    job_id = str(uuid.uuid4())[:8]
    input_path = TEMP_DIR / f"input_{job_id}{ext}"
    output_path = TEMP_DIR / f"reversed_{job_id}.wav"

    try:
        content = await file.read()
        input_path.write_bytes(content)

        engine.clip_and_reverse(
            str(input_path),
            str(output_path),
            start_sec=start_sec,
            duration_sec=duration_sec,
        )

        return FileResponse(
            str(output_path),
            media_type="audio/wav",
            filename=f"reversed_{job_id}.wav",
            headers={"X-Job-ID": job_id},
        )

    except Exception as e:
        raise HTTPException(500, f"Processing failed: {str(e)}")
    finally:
        if input_path.exists():
            os.unlink(input_path)


@app.post("/reverse-recording")
async def reverse_player_recording(file: UploadFile = File(...)):
    """
    Take a player's recorded voice (imitation of the reversed clip)
    and reverse it again — this should produce something close to the original song.
    """
    ext = Path(file.filename or "").suffix.lower()
    if ext not in {".wav", ".mp3", ".aac", ".m4a"}:
        raise HTTPException(400, "Recording must be WAV, MP3, or AAC")

    job_id = str(uuid.uuid4())[:8]
    input_path = TEMP_DIR / f"recording_{job_id}{ext}"
    output_path = TEMP_DIR / f"double_reversed_{job_id}.wav"

    try:
        content = await file.read()
        input_path.write_bytes(content)

        # Simple reverse — no smart processing needed here
        engine.simple_reverse(str(input_path), str(output_path))

        return FileResponse(
            str(output_path),
            media_type="audio/wav",
            filename=f"result_{job_id}.wav",
            headers={"X-Job-ID": job_id},
        )

    except Exception as e:
        raise HTTPException(500, f"Reverse failed: {str(e)}")
    finally:
        if input_path.exists():
            os.unlink(input_path)


@app.delete("/cleanup/{job_id}")
async def cleanup_job(job_id: str, background_tasks: BackgroundTasks):
    """Clean up temporary files for a completed job"""
    def _cleanup():
        for f in TEMP_DIR.glob(f"*{job_id}*"):
            try:
                f.unlink()
            except Exception:
                pass

    background_tasks.add_task(_cleanup)
    return {"status": "cleanup scheduled", "job_id": job_id}


if __name__ == "__main__":
    uvicorn.run(
        "main:app",
        host="0.0.0.0",
        port=8765,
        reload=False,
        workers=2,
    )
