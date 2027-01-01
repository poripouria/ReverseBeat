"""Reverse Beat audio API."""

import logging
import re
import tempfile
import uuid
from pathlib import Path

import soundfile as sf
import uvicorn
from fastapi import BackgroundTasks, FastAPI, File, HTTPException, Query, UploadFile
from fastapi.concurrency import run_in_threadpool
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse
from starlette.background import BackgroundTask

from app.audio_engine import AudioDecodeError, AudioEngine, ClipBoundaryError
from app.models import AnalysisResult, HealthResponse
from app.segment_selector import CandidateSelectionError
from app.singing_detector import (
    SingingDetectionError,
    SingingDetector,
    SingingModelIntegrityError,
    SingingModelUnavailableError,
)
from app.vocal_separator import (
    SeparationCancelledError,
    SeparationError,
    VocalModelIntegrityError,
    VocalModelUnavailableError,
    VocalSeparator,
)


APP_VERSION = "2.1.0"
ALLOWED_AUDIO_EXTENSIONS = {".mp3", ".wav", ".aac", ".m4a", ".ogg", ".flac"}
MAX_UPLOAD_BYTES = 500 * 1024 * 1024
TEMP_DIR = Path(tempfile.gettempdir()) / "reverse_beat"
TEMP_DIR.mkdir(parents=True, exist_ok=True)
logger = logging.getLogger(__name__)

app = FastAPI(
    title="Reverse Beat Audio API",
    description="Audio processing API for the Reverse Beat party game",
    version=APP_VERSION,
)
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)

vocal_separator = VocalSeparator()
singing_detector = SingingDetector.from_environment()
engine = AudioEngine(
    singing_detector=singing_detector,
    vocal_separator=vocal_separator,
)


def _cleanup_files(*paths: Path) -> None:
    for path in paths:
        try:
            path.unlink(missing_ok=True)
        except OSError:
            logger.exception("Could not remove temporary audio file %s", path)


def _input_path(file: UploadFile, job_id: str, prefix: str) -> Path:
    extension = Path(file.filename or "").suffix.lower()
    if extension not in ALLOWED_AUDIO_EXTENSIONS:
        allowed = ", ".join(sorted(ALLOWED_AUDIO_EXTENSIONS))
        raise HTTPException(400, f"Unsupported format: {extension or '(none)'}. Use: {allowed}")
    return TEMP_DIR / f"{prefix}_{job_id}{extension}"


async def _save_upload(file: UploadFile, path: Path) -> None:
    total = 0
    with path.open("wb") as output:
        while chunk := await file.read(1024 * 1024):
            total += len(chunk)
            if total > MAX_UPLOAD_BYTES:
                raise HTTPException(413, "Uploaded audio exceeds the 500 MiB limit")
            output.write(chunk)
    if total == 0:
        raise HTTPException(422, "Uploaded audio file is empty")


def _audio_response(
    path: Path,
    download_name: str,
    job_id: str,
    *cleanup_paths: Path,
    headers: dict[str, str] | None = None,
) -> FileResponse:
    response_headers = {"X-Job-ID": job_id}
    if headers:
        response_headers.update(headers)
    return FileResponse(
        str(path),
        media_type="audio/wav",
        filename=download_name,
        headers=response_headers,
        background=BackgroundTask(_cleanup_files, *cleanup_paths),
    )


@app.get("/health", response_model=HealthResponse)
async def health_check() -> HealthResponse:
    return HealthResponse(status="ok", version=APP_VERSION, engine_ready=True)


@app.post("/analyze", response_model=AnalysisResult)
async def analyze_song(
    file: UploadFile = File(...),
    candidate_index: int = Query(default=0, ge=0),
) -> AnalysisResult:
    job_id = uuid.uuid4().hex[:8]
    input_path = _input_path(file, job_id, "input")
    try:
        await _save_upload(file, input_path)
        return await run_in_threadpool(
            engine.analyze_and_find_best_clip,
            str(input_path),
            job_id,
            candidate_index,
        )
    except HTTPException:
        raise
    except AudioDecodeError as exc:
        raise HTTPException(422, str(exc)) from exc
    except CandidateSelectionError as exc:
        raise HTTPException(422, str(exc)) from exc
    except (
        SingingModelUnavailableError,
        SingingModelIntegrityError,
        VocalModelUnavailableError,
        VocalModelIntegrityError,
    ) as exc:
        raise HTTPException(503, str(exc)) from exc
    except SingingDetectionError as exc:
        logger.exception("Singing analysis failed for job %s", job_id)
        raise HTTPException(500, "Singing analysis failed") from exc
    except SeparationError as exc:
        logger.exception("Vocal separation failed during analysis for job %s", job_id)
        raise HTTPException(500, str(exc)) from exc
    except Exception as exc:
        logger.exception("Audio analysis failed for job %s", job_id)
        raise HTTPException(500, "Audio analysis failed") from exc
    finally:
        await file.close()
        _cleanup_files(input_path)


@app.post("/clip-and-reverse")
async def clip_and_reverse(
    file: UploadFile = File(...),
    start_sec: float = 0.0,
    duration_sec: float = 8.0,
) -> FileResponse:
    job_id = uuid.uuid4().hex[:8]
    input_path = _input_path(file, job_id, "input")
    output_path = TEMP_DIR / f"reversed_{job_id}.wav"
    try:
        await _save_upload(file, input_path)
        sample_rate, start_sample, end_sample = await run_in_threadpool(
            engine.clip_and_reverse,
            str(input_path),
            str(output_path),
            start_sec,
            duration_sec,
        )
        return _audio_response(
            output_path,
            f"reversed_{job_id}.wav",
            job_id,
            input_path,
            output_path,
            headers={
                "X-Original-Sample-Rate": str(sample_rate),
                "X-Clip-Start-Sample": str(start_sample),
                "X-Clip-End-Sample-Exclusive": str(end_sample),
                "X-Clip-Start-Seconds": f"{start_sample / sample_rate:.9f}",
                "X-Clip-End-Seconds": f"{end_sample / sample_rate:.9f}",
            },
        )
    except HTTPException:
        _cleanup_files(input_path, output_path)
        raise
    except (AudioDecodeError, ClipBoundaryError) as exc:
        _cleanup_files(input_path, output_path)
        raise HTTPException(422, str(exc)) from exc
    except Exception as exc:
        _cleanup_files(input_path, output_path)
        logger.exception("Audio reversal failed for job %s", job_id)
        raise HTTPException(500, "Audio reversal failed") from exc
    finally:
        await file.close()


@app.post("/reverse-recording")
async def reverse_player_recording(file: UploadFile = File(...)) -> FileResponse:
    job_id = uuid.uuid4().hex[:8]
    input_path = _input_path(file, job_id, "recording")
    output_path = TEMP_DIR / f"double_reversed_{job_id}.wav"
    try:
        await _save_upload(file, input_path)
        await run_in_threadpool(
            engine.simple_reverse,
            str(input_path),
            str(output_path),
        )
        return _audio_response(
            output_path,
            f"result_{job_id}.wav",
            job_id,
            input_path,
            output_path,
        )
    except HTTPException:
        _cleanup_files(input_path, output_path)
        raise
    except AudioDecodeError as exc:
        _cleanup_files(input_path, output_path)
        raise HTTPException(422, str(exc)) from exc
    except Exception as exc:
        _cleanup_files(input_path, output_path)
        logger.exception("Recording reversal failed for job %s", job_id)
        raise HTTPException(500, "Recording reversal failed") from exc
    finally:
        await file.close()


@app.post("/separate-vocals")
async def separate_vocals(file: UploadFile = File(...)) -> FileResponse:
    """Return the SCNet-isolated vocal stem as a WAV download."""
    job_id = uuid.uuid4().hex[:8]
    input_path = _input_path(file, job_id, "separation_input")
    output_path = TEMP_DIR / f"vocals_{job_id}.wav"
    try:
        await _save_upload(file, input_path)
        result = await run_in_threadpool(vocal_separator.separate, input_path)
        frames_first = result.vocals.T if result.vocals.ndim == 2 else result.vocals
        sf.write(output_path, frames_first, result.sample_rate, subtype="PCM_24", format="WAV")
        response_headers = {
            "X-Separation-Status": "complete",
            "X-Original-Sample-Rate": str(result.sample_rate),
            "X-Output-Duration-Seconds": f"{result.duration_sec:.9f}",
            "X-Separation-Model": str(result.model_metadata["name"]),
            "X-Separation-Model-Version": str(result.model_metadata["version"]),
            "X-Separation-Model-SHA256": str(result.model_metadata["sha256"]),
            "X-Processing-Duration-Seconds": f"{result.processing_time_sec:.6f}",
        }
        return _audio_response(
            output_path,
            f"vocals_{job_id}.wav",
            job_id,
            input_path,
            output_path,
            headers=response_headers,
        )
    except HTTPException:
        _cleanup_files(input_path, output_path)
        raise
    except AudioDecodeError as exc:
        _cleanup_files(input_path, output_path)
        raise HTTPException(422, str(exc)) from exc
    except (VocalModelUnavailableError, VocalModelIntegrityError) as exc:
        _cleanup_files(input_path, output_path)
        raise HTTPException(503, str(exc)) from exc
    except SeparationCancelledError as exc:
        _cleanup_files(input_path, output_path)
        raise HTTPException(503, str(exc)) from exc
    except SeparationError as exc:
        _cleanup_files(input_path, output_path)
        raise HTTPException(500, str(exc)) from exc
    except Exception as exc:
        _cleanup_files(input_path, output_path)
        logger.exception("Vocal separation failed for job %s", job_id)
        raise HTTPException(500, "Vocal separation failed") from exc
    finally:
        await file.close()


@app.delete("/cleanup/{job_id}")
async def cleanup_job(job_id: str, background_tasks: BackgroundTasks) -> dict[str, str]:
    if re.fullmatch(r"[0-9a-f]{8}", job_id) is None:
        raise HTTPException(400, "Invalid job ID")

    def cleanup() -> None:
        for path in TEMP_DIR.glob(f"*{job_id}*"):
            _cleanup_files(path)

    background_tasks.add_task(cleanup)
    return {"status": "cleanup scheduled", "job_id": job_id}


if __name__ == "__main__":
    uvicorn.run("main:app", host="0.0.0.0", port=8765, reload=False, workers=2)
