#!/usr/bin/env bash
# Build STT size-reduction variants on feat/signal-mode (signal mode, offline).
# Same classes7.dex (Asr facade) for all; only the bundled model dir + native libs differ.
set -uo pipefail
cd /media/data/dp/Nevo/nevo-a06-ru-assistant
export ANDROID_HOME=/media/data/dp/emu JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
SRC=orig/SpeechAssistant-stock.apk
mkdir -p apks
SHA=$(git rev-parse --short HEAD)

build() { # $1=asr $2=out
  local asr=$1 out=$2 gigaam=0
  [ "$asr" = gigaam ] && gigaam=1
  echo "==== BUILD ASR=$asr -> $out  ($(date +%T)) ===="
  env PROFILE=car HOST=127.0.0.1:8080 RUSSIAN_ASR=1 NO_CN_SR=1 NO_CN_ENGINE=0 \
      BRIDGE=1 PIPER=1 SIGNAL=1 TERA=0 GIGAAM=$gigaam TTS_HOOK=0 TTS_REWRITE=1 ASR=$asr \
      bash stand/build_sa.sh "$SRC" "$out"
  echo "exit=$? size=$(stat -c%s "$out" 2>/dev/null) bytes"
}

build gigaam "apks/sa-stt-gigaam-$SHA.apk"
build vosk   "apks/sa-stt-vosk-$SHA.apk"

# whisper: wait for the background download, extract int8 model, then build
echo "waiting for whisper download..."
for i in $(seq 1 120); do [ -f downloads/whisper.dl.done ] && break; sleep 5; done
if [ -f downloads/whisper.dl.done ]; then
  rm -rf /tmp/sherpa-onnx-whisper-base
  tar xf downloads/whisper-base.tar.bz2 -C /tmp
  mkdir -p stand/asr-android/whisper
  cp /tmp/sherpa-onnx-whisper-base/encoder.int8.onnx \
     /tmp/sherpa-onnx-whisper-base/decoder.int8.onnx \
     /tmp/sherpa-onnx-whisper-base/tokens.txt stand/asr-android/whisper/
  for f in /tmp/sherpa-onnx-whisper-base/*mel_filters*.onnx; do [ -f "$f" ] && cp "$f" stand/asr-android/whisper/; done
  echo "whisper model files:"; ls -la stand/asr-android/whisper/
  build whisper "apks/sa-stt-whisper-$SHA.apk"
else
  echo "WHISPER download not ready after wait; skipping whisper variant"
fi
echo "ALL_DONE $(date +%T)"
