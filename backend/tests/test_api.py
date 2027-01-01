import io

import numpy as np
import soundfile as sf
from fastapi.testclient import TestClient

import main
from app.audio_engine import load_audio_file
from app.vocal_separator import SeparationResult
from app.vocal_separator import VocalModelUnavailableError


client = TestClient(main.app)


def _wav_bytes(duration=12.0, sample_rate=8000):
    time = np.arange(round(duration * sample_rate), dtype=np.float32) / sample_rate
    audio = np.stack(
        [
            0.2 * np.sin(2 * np.pi * 220 * time),
            0.15 * np.sin(2 * np.pi * 330 * time),
        ],
        axis=1,
    )
    output = io.BytesIO()
    sf.write(output, audio, sample_rate, format="WAV", subtype="PCM_16")
    return output.getvalue()


def test_clip_endpoint_returns_exact_duration_and_cleans_temporary_files():
    response = client.post(
        "/clip-and-reverse",
        params={"start_sec": 1.0, "duration_sec": 8.0},
        files={"file": ("test.wav", _wav_bytes(), "audio/wav")},
    )

    assert response.status_code == 200
    assert response.headers["content-type"] == "audio/wav"
    assert response.headers["x-original-sample-rate"] == "8000"
    assert response.headers["x-clip-start-sample"] == "8000"
    assert response.headers["x-clip-end-sample-exclusive"] == "72000"
    assert float(response.headers["x-clip-start-seconds"]) == 1.0
    assert float(response.headers["x-clip-end-seconds"]) == 9.0
    sample_data, sample_rate = sf.read(io.BytesIO(response.content), always_2d=True)
    assert sample_data.shape == (sample_rate * 8, 2)
    job_id = response.headers["x-job-id"]
    assert not list(main.TEMP_DIR.glob(f"*{job_id}*"))


def test_clip_endpoint_rejects_out_of_range_and_nonfinite_timestamps():
    payload = _wav_bytes()
    response = client.post(
        "/clip-and-reverse",
        params={"start_sec": 5.0, "duration_sec": 8.0},
        files={"file": ("test.wav", payload, "audio/wav")},
    )
    assert response.status_code == 422

    response = client.post(
        "/clip-and-reverse",
        params={"start_sec": "nan", "duration_sec": 8.0},
        files={"file": ("test.wav", payload, "audio/wav")},
    )
    assert response.status_code == 422


def test_upload_validation_and_invalid_audio_errors():
    unsupported = client.post(
        "/analyze",
        files={"file": ("song.txt", b"not audio", "text/plain")},
    )
    assert unsupported.status_code == 400

    empty = client.post(
        "/analyze",
        files={"file": ("empty.wav", b"", "audio/wav")},
    )
    assert empty.status_code == 422


def test_analyze_rejects_unavailable_alternative_index():
    response = client.post(
        "/analyze",
        params={"candidate_index": 1},
        files={"file": ("song.wav", _wav_bytes(), "audio/wav")},
    )

    assert response.status_code == 422
    assert "requires the singing detector" in response.json()["detail"]


def test_separation_endpoint_returns_service_unavailable_without_model(
    tmp_path,
    monkeypatch,
):
    class MissingModelSeparator:
        def separate(self, path):
            raise VocalModelUnavailableError("SCNet model asset is missing")

    monkeypatch.setattr(main, "vocal_separator", MissingModelSeparator())
    response = client.post(
        "/separate-vocals",
        files={"file": ("song.wav", _wav_bytes(), "audio/wav")},
    )

    assert response.status_code == 503
    assert "SCNet model asset is missing" in response.json()["detail"]
    assert not list(main.TEMP_DIR.glob("*separation_input_*.wav"))


def test_separation_endpoint_streams_metadata_and_cleans_artifacts(monkeypatch):
    class TestSeparator:
        def separate(self, path):
            audio, sample_rate = load_audio_file(path, mono=False)
            return SeparationResult(
                vocals=audio,
                instrumental=None,
                sample_rate=sample_rate,
                duration_sec=audio.shape[-1] / sample_rate,
                model_metadata={
                    "name": "SCNet",
                    "version": "test",
                    "sha256": "0" * 64,
                },
                processing_time_sec=0.01,
            )

    monkeypatch.setattr(main, "vocal_separator", TestSeparator())
    response = client.post(
        "/separate-vocals",
        files={"file": ("song.wav", _wav_bytes(duration=8.0), "audio/wav")},
    )

    assert response.status_code == 200
    assert response.headers["x-separation-status"] == "complete"
    assert response.headers["x-separation-model"] == "SCNet"
    assert float(response.headers["x-output-duration-seconds"]) == 8.0
    audio, sample_rate = sf.read(io.BytesIO(response.content), dtype="float32", always_2d=True)
    assert audio.shape == (sample_rate * 8, 2)
    job_id = response.headers["x-job-id"]
    assert not list(main.TEMP_DIR.glob(f"*{job_id}*"))


def test_cleanup_endpoint_validates_job_id():
    assert client.delete("/cleanup/not-a-job-id").status_code == 400
