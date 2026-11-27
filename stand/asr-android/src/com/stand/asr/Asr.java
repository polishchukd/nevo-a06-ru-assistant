/*
 * Russian Voice Assistant modification for Changan A06 (C390).
 * Copyright (c) 2026 Tecrow.
 * Licensed under the PolyForm Noncommercial License 1.0.0 — noncommercial use only. See LICENSE.
 * Independent modification — not affiliated with or endorsed by Changan Automobile.
 */
package com.stand.asr;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

/**
 * Pluggable offline Russian ASR facade. RuBridge drives this with the same
 * init/ready/reset/accept/finish contract it used for GigaAsr; the concrete
 * backend is chosen at runtime by which model directory is present in the APK
 * assets, so a single classes7.dex serves every STT variant:
 *
 *   assets/gigaam/      -> GigaAsr   (GigaAM-v3 CTC, sherpa-onnx, ~319 MB)  [baseline]
 *   assets/whisper/     -> WhisperAsr (sherpa-onnx Whisper base int8, ~140 MB)
 *   assets/vosk-model/  -> VoskAsr   (Vosk small-RU, ~88 MB)
 *
 * Exactly one model directory is bundled per build (see build_sa.sh ASR= flag),
 * so detection is unambiguous. This is the size-reduction lever: the ASR model
 * dominates the APK, and swapping it is the cheapest way to shrink the package.
 */
public final class Asr {
    private static final String TAG = "Asr";

    private static final int NONE = 0, GIGAAM = 1, WHISPER = 2, VOSK = 3;
    private static volatile int backend = NONE;
    private static Context appCtx;

    public static void init(final Context c) {
        appCtx = c.getApplicationContext();
        if (backend != NONE) return;
        int b = detect(appCtx);
        Log.i(TAG, "ASR backend = " + name(b));
        switch (b) {
            case GIGAAM:  GigaAsr.init(appCtx);   break;
            case WHISPER: WhisperAsr.init(appCtx); break;
            case VOSK:    VoskAsr.init(appCtx);    break;
            default: Log.e(TAG, "no ASR model found in assets (gigaam/whisper/vosk-model)"); return;
        }
        backend = b;
    }

    private static int detect(Context c) {
        try {
            AssetManager am = c.getAssets();
            if (nonEmpty(am, "gigaam"))     return GIGAAM;
            if (nonEmpty(am, "whisper"))    return WHISPER;
            if (nonEmpty(am, "vosk-model")) return VOSK;
        } catch (Throwable t) { Log.e(TAG, "detect", t); }
        return NONE;
    }

    private static boolean nonEmpty(AssetManager am, String dir) {
        try { String[] l = am.list(dir); return l != null && l.length > 0; }
        catch (Throwable t) { return false; }
    }

    private static String name(int b) {
        return b == GIGAAM ? "gigaam" : b == WHISPER ? "whisper" : b == VOSK ? "vosk" : "none";
    }

    public static boolean ready() {
        switch (backend) {
            case GIGAAM:  return GigaAsr.ready();
            case WHISPER: return WhisperAsr.ready();
            case VOSK:    return VoskAsr.ready();
            default:      return false;
        }
    }

    public static void reset() {
        switch (backend) {
            case GIGAAM:  GigaAsr.reset();   break;
            case WHISPER: WhisperAsr.reset(); break;
            case VOSK:    VoskAsr.reset();    break;
        }
    }

    public static void accept(byte[] pcm, int len) {
        switch (backend) {
            case GIGAAM:  GigaAsr.accept(pcm, len);   break;
            case WHISPER: WhisperAsr.accept(pcm, len); break;
            case VOSK:    VoskAsr.accept(pcm, len);    break;
        }
    }

    public static String finish() {
        switch (backend) {
            case GIGAAM:  return GigaAsr.finish();
            case WHISPER: return WhisperAsr.finish();
            case VOSK:    return VoskAsr.finish();
            default:      return "";
        }
    }

    private Asr() {}
}
