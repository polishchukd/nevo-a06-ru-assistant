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
import com.k2fsa.sherpa.onnx.FeatureConfig;
import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineStream;
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * sherpa-onnx Whisper (base, int8) offline Russian ASR backend.
 *
 * Drop-in replacement for GigaAsr behind the Asr facade: same accumulate-then-decode
 * flow (audio arrives as chunks between wp==1 start and wp==3 end; we buffer the whole
 * utterance and run one offline decode). Whisper is multilingual, so we pin language="ru".
 *
 * Uses the SAME native lib already bundled for GigaAM (libsherpa-onnx-jni.so) — no extra
 * .so. Model assets (encoder.int8.onnx + decoder.int8.onnx + tokens.txt + *mel_filters*,
 * ~140 MB) unpack from apk assets to filesDir once. Standard Whisper 80-bin log-mel.
 */
public final class WhisperAsr {
    private static final String TAG = "WhisperAsr";
    private static final String ASSET_DIR = "whisper";   // apk assets/whisper
    private static final String ENCODER = "encoder.int8.onnx";
    private static final String DECODER = "decoder.int8.onnx";
    private static final String TOKENS = "tokens.txt";
    private static final int FEAT_DIM = 80;              // Whisper = 80 mel bins
    private static final int RATE = 16000;
    private static final int THREADS = 3;

    private static volatile OfflineRecognizer rec;
    private static Context appCtx;
    private static final ByteArrayOutputStream buf = new ByteArrayOutputStream(1 << 20);

    public static void init(final Context c) {
        appCtx = c.getApplicationContext();
        if (rec != null) return;
        new Thread(new Runnable() { public void run() { ensure(); } }).start();
    }

    private static synchronized boolean ensure() {
        if (rec != null) return true;
        try {
            if (appCtx == null) return false;
            File dir = new File(appCtx.getFilesDir(), ASSET_DIR);
            File enc = new File(dir, ENCODER), dec = new File(dir, DECODER), toks = new File(dir, TOKENS);
            if (!enc.exists() || !dec.exists() || !toks.exists()) {
                Log.i(TAG, "unpacking Whisper assets to " + dir + " (~140 MB, one-time)");
                unpackAssets(ASSET_DIR, dir);
            }
            OfflineWhisperModelConfig whisper = OfflineWhisperModelConfig.builder()
                    .setEncoder(enc.getAbsolutePath())
                    .setDecoder(dec.getAbsolutePath())
                    .setLanguage("ru")
                    .setTask("transcribe")
                    .build();
            OfflineModelConfig model = OfflineModelConfig.builder()
                    .setWhisper(whisper)
                    .setTokens(toks.getAbsolutePath())
                    .setNumThreads(THREADS)
                    .setDebug(false)
                    .setProvider("cpu")
                    .build();
            FeatureConfig feat = FeatureConfig.builder().setSampleRate(RATE).setFeatureDim(FEAT_DIM).build();
            OfflineRecognizerConfig cfg = OfflineRecognizerConfig.builder()
                    .setFeatureConfig(feat)
                    .setOfflineModelConfig(model)
                    .setDecodingMethod("greedy_search")
                    .build();
            long t0 = System.currentTimeMillis();
            rec = new OfflineRecognizer(cfg);
            Log.i(TAG, "recognizer ready in " + (System.currentTimeMillis() - t0) + "ms");
            return true;
        } catch (Throwable t) { Log.e(TAG, "ensure", t); return false; }
    }

    public static boolean ready() { return rec != null; }

    public static void reset() { synchronized (buf) { buf.reset(); } }

    public static void accept(byte[] pcm, int len) {
        if (pcm == null || len <= 0) return;
        synchronized (buf) { buf.write(pcm, 0, Math.min(len, pcm.length)); }
    }

    public static String finish() {
        if (!ensure()) { Log.e(TAG, "finish: recognizer not ready"); return ""; }
        byte[] b;
        synchronized (buf) { b = buf.toByteArray(); buf.reset(); }
        if (b.length < RATE / 25 * 2) return "";   // <40 ms of audio -> nothing
        float[] f = new float[b.length / 2];
        for (int i = 0; i < f.length; i++) {
            int lo = b[2 * i] & 0xff, hi = b[2 * i + 1];
            f[i] = ((short) ((hi << 8) | lo)) / 32768f;
        }
        OfflineStream st = null;
        try {
            long t0 = System.currentTimeMillis();
            st = rec.createStream();
            st.acceptWaveform(f, RATE);
            rec.decode(st);
            String text = rec.getResult(st).getText();
            Log.i(TAG, "decoded " + f.length + " samples (" + (f.length * 1000L / RATE) + "ms) in "
                    + (System.currentTimeMillis() - t0) + "ms: " + text);
            return text == null ? "" : text.trim();
        } catch (Throwable t) { Log.e(TAG, "finish", t); return ""; }
        finally { if (st != null) try { st.release(); } catch (Throwable ignored) {} }
    }

    private static void unpackAssets(String assetDir, File outDir) throws Exception {
        AssetManager am = appCtx.getAssets();
        String[] list = am.list(assetDir);
        if (list == null || list.length == 0) {   // it's a file
            outDir.getParentFile().mkdirs();
            InputStream in = am.open(assetDir);
            OutputStream out = new FileOutputStream(outDir);
            byte[] bb = new byte[1 << 16]; int n;
            while ((n = in.read(bb)) > 0) out.write(bb, 0, n);
            in.close(); out.close();
            return;
        }
        outDir.mkdirs();
        for (String name : list) unpackAssets(assetDir + "/" + name, new File(outDir, name));
    }

    private WhisperAsr() {}
}
