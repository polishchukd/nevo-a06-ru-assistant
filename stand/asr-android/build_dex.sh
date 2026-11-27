#!/usr/bin/env bash
# Compile com/stand/** (RuBridge + Asr facade + GigaAsr + WhisperAsr + VoskAsr + Ru2Zh + TeraTts)
# + sherpa-onnx java-api + vosk/jna jars into build/dex7/classes.dex (=> classes7.dex inside the
# patched SpeechAssistant.apk). A single dex carries every STT backend; the Asr facade picks one at
# runtime by which model dir is bundled, so the same classes7.dex serves gigaam/whisper/vosk builds.
set -euo pipefail
D="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
AJAR="${ANDROID_JAR:-${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}/platforms/android-34/android.jar}"
BT="${BUILD_TOOLS_DIR:-${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}/build-tools/34.0.0}"
[ -x "${JAVA_HOME:-}/bin/javac" ] || export JAVA_HOME=/opt/homebrew/opt/openjdk@17; export PATH="$JAVA_HOME/bin:$PATH"
rm -rf "$D/build/dex7" "$D/build/stubs"; mkdir -p "$D/build/dex7" "$D/build/stubs"
# sherpa-onnx java sources (GigaAM + Whisper ASR run on sherpa-onnx); include if present.
SHERPA_SRC=""; [ -d "$D/sherpa-src" ] && SHERPA_SRC="$(find "$D/sherpa-src" -name '*.java')"
# COMPILE-ONLY stubs of the app's own interfaces (ICaTts/ICaStreamTts/ICaTtsCallback for PiperCaTts).
# Compiled to build/stubs and put ONLY on the classpath — NOT fed to d8 (would duplicate app classes).
STUB_CP=""
if [ -d "$D/src-stubs" ]; then
  javac -source 17 -target 17 -d "$D/build/stubs" -classpath "$AJAR" $(find "$D/src-stubs" -name '*.java')
  STUB_CP=":$D/build/stubs"
fi
# onnxruntime-android Java API (ai.onnxruntime.*) for TeraTTS — classes only; libonnxruntime.so is the
# stock one, we bundle just libonnxruntime4j_jni.so (build_sa PIPER block).
ORT_JAR="$D/libs/ort-android-classes.jar"; [ -f "$ORT_JAR" ] || ORT_JAR=""
# Vosk Java API (org.vosk.*) + JNA (com.sun.jna.*) for the Vosk ASR backend. Compiled into the dex;
# the native libvosk.so + libjnidispatch.so are bundled by build_sa (ASR=vosk). Harmless dead code in
# gigaam/whisper builds (the Asr facade never touches them there).
VOSK_JAR="$D/libs/vosk-classes.jar"; [ -f "$VOSK_JAR" ] || VOSK_JAR=""
JNA_JAR="$D/libs/jna-classes.jar"; [ -f "$JNA_JAR" ] || JNA_JAR=""
CP="$AJAR"
[ -n "$ORT_JAR" ]  && CP="$CP:$ORT_JAR"
[ -n "$VOSK_JAR" ] && CP="$CP:$VOSK_JAR"
[ -n "$JNA_JAR" ]  && CP="$CP:$JNA_JAR"
CP="$CP$STUB_CP"
javac -source 17 -target 17 -encoding UTF-8 -d "$D/build/dex7" \
  -classpath "$CP" \
  $(find "$D/src/com/stand" -name '*.java') $SHERPA_SRC
D8_JARS="$(find "$D/build/dex7" -name '*.class')"
[ -n "$ORT_JAR" ]  && D8_JARS="$D8_JARS $ORT_JAR"
[ -n "$VOSK_JAR" ] && D8_JARS="$D8_JARS $VOSK_JAR"
[ -n "$JNA_JAR" ]  && D8_JARS="$D8_JARS $JNA_JAR"
"$BT/d8" --min-api 29 --lib "$AJAR" --output "$D/build/dex7" $D8_JARS
echo "classes7.dex: $(ls -la "$D/build/dex7/classes.dex" | awk '{print $5}') bytes"
