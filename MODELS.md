# Model weights not tracked by git

Two model files exceed GitHub's 100 MB per‑file limit and are therefore **excluded from git**
(see `.gitignore`). They are required to build. Place them at exactly these paths:

| File | Size | Path |
|---|---|---|
| GigaAM‑v3 CTC (int8) | 214 MB | `stand/asr-android/gigaam/model.int8.onnx` |
| TeraTTS distilled sampler (4‑step) | 245 MB | `tools/tera-tts-java/assets/models/sampler_distilled_cfg3_4step.onnx` |

All the other model files (TeraTTS `text_encoder` / `duration_predictor` / `vocoder`, the tokens, styles,
accent dict, and the JNI `.so` libs) are under the limit and **are** committed.

## Where to get them

- **GigaAM‑v3** — export/convert from the upstream repo
  <https://github.com/salute-developers/GigaAM> to a sherpa‑onnx int8 CTC `model.int8.onnx`
  (the `is_giga_am` metadata + 64‑mel feature config must be present).
- **TeraTTS sampler** — from the upstream TeraTTS / TeraSpace weights
  <https://github.com/Tera2Space/TeraTTS> · <https://huggingface.co/TeraSpace>.

If you distribute a release, attach these two files as **release assets** (or use Git LFS) rather than
committing them.

## STT size-reduction variants (feat/signal-mode-stt)

The ASR model dominates the APK. `build_sa.sh ASR=gigaam|vosk|whisper` swaps it; **default is now `vosk`** (promoted; smallest APK). The
`com.stand.asr.Asr` facade picks the backend at runtime from the bundled model dir.
Weights are NOT tracked by git — place them at these paths before building:

| Variant | Model | Size | Path | Get |
|---|---|---|---|---|
| gigaam | GigaAM-v3 CTC int8 | ~319 MB | `stand/asr-android/gigaam/model.int8.onnx` | see above |
| vosk (default) | Vosk small-RU 0.22 | ~88 MB | `stand/asr-android/vosk-model/` | <https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip> (unzip, rename dir to `vosk-model`) |
| whisper | sherpa-onnx Whisper base int8 | ~160 MB | `stand/asr-android/whisper/{encoder,decoder}.int8.onnx,tokens.txt` | <https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-base.tar.bz2> (rename `base-encoder.int8.onnx`->`encoder.int8.onnx`, `base-decoder.int8.onnx`->`decoder.int8.onnx`, `base-tokens.txt`->`tokens.txt`) |

Native deps (tracked): `libvosk.so` + `libjnidispatch.so` (vosk), `libsherpa-onnx-jni.so` (gigaam/whisper).
Java deps (tracked): `stand/asr-android/libs/vosk-classes.jar`, `jna-classes.jar`.
