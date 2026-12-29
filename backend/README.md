# Audio backend

Install the backend and test dependencies with `python -m pip install -r requirements-dev.txt`.
Run the API from this directory with `python main.py`.

## Clip analysis and timing

The local Android analyzer and Python analyzer use RMS/spectral heuristics only. They are
ranking signals, not calibrated probabilities; they return zero confidence and mark analysis
unsuccessful so the game requires manual selection. A missing candidate is not replaced with
a confident middle-of-song guess.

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
