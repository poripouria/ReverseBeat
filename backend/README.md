# Audio backend

Create the backend environment and install its dependencies from this directory:

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements-dev.txt
```

## Android emulator

The Android 2.1.2 app analyzes songs locally with an uncalibrated on-device heuristic; clip
preview and reversal also stay on-device. The backend's `POST /analyze` endpoint remains
available for backend clients, but the Android app does not require a running backend. When
running backend clients from the Android emulator, forward its port to the development host:

```powershell
adb reverse tcp:8765 tcp:8765
.\.venv\Scripts\python.exe main.py
```

Backend clients that cannot reach the server should provide their own fallback; the Android
app's local analysis and manual six-second clip selection do not depend on backend availability.

Without both `ELEMUSIC_MODEL_DIR` and a verified `SCNET_MODEL_PATH`, `/analyze` uses the
uncalibrated heuristic path. Model-backed suggestions remain uncalibrated and require manual
confirmation in the app.

## Singing detection and clip selection

`POST /analyze` retains the existing response shape. With no singing model configured, it uses
the existing uncalibrated heuristic and continues to require manual selection. With both the
Elemusic model and SCNet configured, the backend classifies overlapping 3-second, 16 kHz
mix/stem windows, aggregates frame scores, and refines vocal onsets using the separated-stem
RMS envelope, spectral flux, and model frame activity. Spoken-vocal regions are returned by
the detector separately from singing; only singing regions are eligible for clip selection.

The first quality-eligible onset is selected, not the highest-scoring onset in the song.
Candidates need sufficient vocal duration, vocal presence in the clip, and (when available)
vocal-to-instrumental energy. That energy ratio is a clarity proxy, not a measured separator
leakage score. Candidate scoring includes model-score persistence and vocal continuity, not
overall loudness. Alternatives are temporally distinct and deterministic.
`candidate_index` on `/analyze` selects one of those candidates on a repeat analysis; an
unavailable index returns HTTP 422 rather than fabricating a timestamp.

All exposed `confidence` values remain zero. The classifier's scores and candidate quality
ranking are uncalibrated for ReverseBeat, so the response remains `analysis_successful=false`
and requires manual confirmation. The configured thresholds are provisional until the
song-level evaluation described below is run on held-out Persian and English tracks.

### Optional Elemusic model

The integration uses `elemusic-voicedetect-v1` as the best licensing candidate found for
evaluation: 1,664,323 parameters, 6,687,436-byte weights, CPU PyTorch inference, and a 3-second
16 kHz mix-plus-vocal-stem input with 38 output frames. Its Apache-2.0 code/weights and
published training provenance cite CC BY 4.0, CC0, and synthetic sources. The VocalSet
dataset record independently lists CC BY 4.0, as does OpenSLR's LibriSpeech subset. The
model's published config specifies `spleeter:4stems-16kHz-mit`; this project uses SCNet, so
the stem input is a domain shift that needs testing. The model author's held-out test claims
(500 synthetic 3-second clips) are 0.9467 ROC-AUC, 0.9600 PR-AUC, and 97.09% precision;
reported recall is 80.0% over its full SNR range. These are not independent results, do not
establish Persian or real-song performance, and do not demonstrate score calibration. No
inference latency or peak-memory benchmark is published in the reviewed material.

SMAD was evaluated but is not integrated: its model card discloses MUSDB18-HQ
(CC BY-NC-SA 4.0) and crawled real-world training audio without a license grant. The model
card reports 87.95% accuracy / 0.879 macro F1 on its source-disjoint synthetic test split,
but singing recall is 0.752 and Persian is untested. Its small size does not resolve those
licensing or generalization concerns.

The Elemusic weights are not bundled or downloaded by the application. Install the optional
runtime and place the two verified model files in a local directory:

```powershell
python -m pip install elemusic-voicedetect==1.0.1
hf download elemusic/elemusic-voicedetect-v1 model.safetensors config.json `
  --local-dir models\elemusic-voicedetect-v1
$env:ELEMUSIC_MODEL_DIR = (Resolve-Path models\elemusic-voicedetect-v1).Path
```

The application verifies the weights against the pinned SHA-256 before loading. No model
download occurs at server startup. This optional package depends on PyTorch and increases
runtime size; it is deliberately not part of the default requirements.
Model source and license: [Elemusic model card](https://huggingface.co/elemusic/elemusic-voicedetect-v1),
[upstream code and Apache-2.0 license](https://github.com/eleMusicLabs/elemusic-voicedetect).

### Reproducible evaluation

`app/evaluation.py` evaluates one record per complete song and reports singing precision,
recall, F1, instrumental false-positive rate, matched-onset MAE/error percentiles, candidate
selection success, clip-boundary accuracy, processing time, and peak RSS. It reports results
separately by language (`fa`/`en`) and split (`validation`/`test`), and includes the original
RMS/spectral heuristic baseline. The manifest template is
`evaluation/manifest.template.json`; populate it with locally supplied, properly licensed
tracks and annotations. Audio is not committed. Duplicate audio files/track IDs are rejected
to prevent song-level leakage.

Each track record requires `track_id`, `audio_file`, `language` (`fa`, `en`, or `und`),
`split` (`validation` or `test`), `duration_sec`, `vocal_regions` (`start_sec`/`end_sec`),
and `vocal_onsets_sec`; optional `expected_clip_onset_sec` annotates the first suitable onset
for clip-boundary evaluation. `style` and `notes` can document genre or recording conditions.
The JSON schema is `evaluation/manifest.schema.json`. Use entire songs as records. The
evaluation reports raw-score Brier score, expected calibration error, and threshold sweeps;
choose thresholds on validation songs only, then report the untouched test split.

```powershell
python -m app.evaluation path\to\your-manifest.json
```

No Persian or English song evaluation numbers are claimed until local annotated tracks and
both model assets are supplied and this command completes. The existing SCNet smoke test
uses generated synthetic audio only; it is not multilingual singing-detection evaluation.

Game playback uses the selected six-second clip directly. Earlier Android code added one
second of padding on each side, making an eight-second playback/reverse clip and shifting
starts at the beginning of a song. That padding has been removed. Both processors validate
clip boundaries and extract sample-aligned audio instead of shortening a clip at the file edge.
The `/clip-and-reverse` response reports the original sample rate and exclusive source
sample bounds (plus their exact seconds equivalents) in headers.

## Vocal separation model

`POST /separate-vocals` uses the CPU ONNX Runtime implementation of SCNet and returns a PCM
24-bit WAV. Response headers identify the model/version, verified SHA-256, original sample
rate, output duration, and processing duration. The ONNX asset is intentionally not bundled
or downloaded by the server. Configure its path with `SCNET_MODEL_PATH`; the default is
`backend/models/scnet.int8.onnx`. The default expected digest and model revision are pinned
in `app/vocal_separator.py`. For a reviewed alternate build, explicitly configure
`SCNET_MODEL_SHA256` and `SCNET_MODEL_VERSION` as well.

Download the pinned asset separately (the project does not redistribute it):

```powershell
New-Item -ItemType Directory -Force models
Invoke-WebRequest `
  -Uri https://huggingface.co/audiojs/scnet/resolve/e71bcdb42bce1d62b7fae25ba90fcbcf90f73f46/scnet.int8.onnx `
  -OutFile models\scnet.int8.onnx
```

SCNet was selected over the upstream PyTorch checkpoint because the pinned ONNX graph avoids
a PyTorch inference dependency and is a 12.9 MB download while retaining the upstream model
contract. Published alternatives include Open-Unmix (smaller per-target CPU graphs but lower
reported MUSDB18 preview vocal SDR), HTDemucs (larger, about 174 MB and slower on CPU), and
SCNet-large (higher reported quality but a larger graph). The source ONNX graph and its
pre/post-processing contract are independently verified before use; raw waveform input is
not passed directly to the network.

The verified `audiojs/scnet` artifact is 12,900,277 bytes
(`98228931494151762a1c4ab1ec7899a894b1f81fd4a509921a9d2f9bacc50845`), from repository
revision `e71bcdb42bce1d62b7fae25ba90fcbcf90f73f46`. It is SCNet (10.1M parameters at
half-width), trained on MUSDB18-HQ, and produces drums, bass, other, and vocals. Its ONNX
graph is not a waveform interface:

* Input: float32 `mix_spec [1, 4, 2049, 476]`; output: float32
  `stems_spec [1, 16, 2049, 476]`.
* Stereo left/right real and imaginary spectrogram planes are packed in the graph's channel
  axis. The graph contains the network only; centered STFT/iSTFT and chunking are external.
* Inference uses 44.1 kHz, a 4096-point rectangular-window STFT, 1024-sample hop,
  reflect-centering, `1/sqrt(4096)` normalization, and the matching overlap-add inverse.
  485,100-sample (11-second) segments are run every 121,275 samples (25% step), with
  weighted overlap-add. The waveform is standardized before inference and its scale is
  restored afterward; duration and sample count are fitted back to the original input.
* CPU execution is provided by `onnxruntime==1.22.1`. The model session is lazy-loaded,
  SHA-256 checked, reused between requests, and configured for sequential CPU inference.
  The compact file stores mostly int8 weights, but ONNX Runtime expands computations to
  float32; its 12.9 MB download size is not a promise of 12.9 MB runtime memory.

Model code: [starrytong/SCNet](https://github.com/starrytong/SCNet), MIT. The checkpoint
distributed by Music-Source-Separation-Training is reported as MIT; the SCNet author also
confirmed the released weights' MIT license. The training data is a separate licensing
question: MUSDB18-HQ is licensed for educational use, and the relationship between that
restriction and commercial use of weights derived from it is not resolved here. No model
weights are redistributed by this project, and commercial deployment or redistribution
requires a separate legal review. The Python inference pipeline follows the published
SCNet contract and the MIT-licensed `@audio/neural-separate` 0.7.1 implementation; see its
[license and source](https://github.com/audiojs/neural/tree/main/packages/neural-separate).

## Tests

Run the backend suite from this directory:

```powershell
python -m pytest
```

Compressed formats such as MP3, AAC, and M4A require an FFmpeg executable available to the
decoder. Audio-format fixture tests skip encoders that are not available in the installed
FFmpeg build. The SCNet smoke test is skipped until `SCNET_MODEL_PATH` is configured; with
the verified asset available, it performs real CPU inference against generated stereo test
audio and reports elapsed time, peak process RSS, sample alignment, and stem-vs-mixture
metrics.
