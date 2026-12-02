/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.prefs.Preferences;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;

/**
 * Shared audio analysis for every module (Alchemy Plus).
 *
 * One input is analysed once for the whole application. Modules read it with
 * {@code audio.getLevel()}, {@code audio.getBass()}, {@code audio.getHigh()},
 * {@code audio.getBeatCount()} and {@code audio.getBpm()}, or register a
 * {@link BeatListener}. The engine starts the first time a module calls
 * {@link #use()} or the Audio panel is opened, and its settings are remembered.
 */
public final class AlcAudio {

    /** Called on the audio thread when a beat is detected - keep it quick. */
    public interface BeatListener {

        void beat(int beatCount, float strength);
    }

    private static final AlcAudio INSTANCE = new AlcAudio();
    private static final float RATE = 44100f;

    public static AlcAudio get() {
        return INSTANCE;
    }

    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/audio");

    // ---- Settings (persisted)
    private volatile String inputName;
    private volatile int sensitivity;   // 0..100  higher = more beats
    private volatile int beatGapMs;     // minimum time between beats
    private volatile int gain;          // percent, 25..400
    private volatile boolean autoGain;
    private volatile int bassHz;        // low-pass cutoff for "bass"
    private volatile int smoothing;     // 0..100

    // ---- Live values
    private volatile float level, bass, high;
    private volatile int beatCount;
    private volatile long lastBeatTime;
    private volatile float bpm;
    private volatile String status = "Off";

    private final List<BeatListener> beatListeners = new CopyOnWriteArrayList<BeatListener>();
    private Thread thread;
    private volatile boolean running;

    private AlcAudio() {
        inputName = prefs.get("input", null);
        sensitivity = prefs.getInt("sensitivity", 50);
        beatGapMs = prefs.getInt("beatGap", 180);
        gain = prefs.getInt("gain", 100);
        autoGain = prefs.getBoolean("autoGain", true);
        bassHz = prefs.getInt("bassHz", 140);
        smoothing = prefs.getInt("smoothing", 40);
    }

    // ================================================================ API

    /** Make sure the engine is running (call from a module's setup). */
    public synchronized void use() {
        if (!running) {
            start();
        }
    }

    /** Overall loudness, 0..1 */
    public float getLevel() {
        return level;
    }

    /** Low-frequency energy (kick, bassline), 0..1 */
    public float getBass() {
        return bass;
    }

    /** High-frequency energy (hats, snares, vocals' air), 0..1 */
    public float getHigh() {
        return high;
    }

    /** Increments once per detected beat - compare with a stored value to catch new beats */
    public int getBeatCount() {
        return beatCount;
    }

    /** Milliseconds since the last beat (large if none yet) */
    public long msSinceBeat() {
        return lastBeatTime == 0 ? Long.MAX_VALUE : System.currentTimeMillis() - lastBeatTime;
    }

    /** Estimated tempo from recent beats, or 0 if unknown */
    public float getBpm() {
        return bpm;
    }

    public boolean isRunning() {
        return running;
    }

    public String getStatus() {
        return status;
    }

    public void addBeatListener(BeatListener l) {
        beatListeners.add(l);
    }

    public void removeBeatListener(BeatListener l) {
        beatListeners.remove(l);
    }

    // ---------------------------------------------------------- Inputs

    private static AudioFormat format() {
        return new AudioFormat(RATE, 16, 1, true, false);
    }

    /** Names of every input that can be recorded from */
    public List<String> getInputNames() {
        List<String> names = new ArrayList<String>();
        DataLine.Info want = new DataLine.Info(TargetDataLine.class, format());
        for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
            try {
                if (AudioSystem.getMixer(mi).isLineSupported(want)) {
                    names.add(mi.getName());
                }
            } catch (Exception ex) {
            }
        }
        return names;
    }

    public String getInputName() {
        return inputName;
    }

    public synchronized void setInputName(String name) {
        inputName = name;
        prefs.put("input", name);
        if (running) {
            stop();
            start();
        }
    }

    // ---------------------------------------------------------- Settings

    public int getSensitivity() {
        return sensitivity;
    }

    public void setSensitivity(int v) {
        sensitivity = clamp(v, 0, 100);
        prefs.putInt("sensitivity", sensitivity);
    }

    public int getBeatGap() {
        return beatGapMs;
    }

    public void setBeatGap(int ms) {
        beatGapMs = clamp(ms, 60, 1000);
        prefs.putInt("beatGap", beatGapMs);
    }

    public int getGain() {
        return gain;
    }

    public void setGain(int percent) {
        gain = clamp(percent, 25, 400);
        prefs.putInt("gain", gain);
    }

    public boolean isAutoGain() {
        return autoGain;
    }

    public void setAutoGain(boolean on) {
        autoGain = on;
        prefs.putBoolean("autoGain", on);
    }

    public int getBassHz() {
        return bassHz;
    }

    public void setBassHz(int hz) {
        bassHz = clamp(hz, 40, 400);
        prefs.putInt("bassHz", bassHz);
    }

    public int getSmoothing() {
        return smoothing;
    }

    public void setSmoothing(int v) {
        smoothing = clamp(v, 0, 100);
        prefs.putInt("smoothing", smoothing);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // ====================================================== Engine

    private synchronized void start() {
        List<String> names = getInputNames();
        String pick = null;
        if (inputName != null && names.contains(inputName)) {
            pick = inputName;
        }
        if (pick == null) {
            // Prefer a Voicemeeter output bus (the mix) over a microphone
            for (String n : names) {
                if (n.toLowerCase().contains("voicemeeter out")) {
                    pick = n;
                    break;
                }
            }
        }
        if (pick == null && !names.isEmpty()) {
            pick = names.get(0);
        }
        if (pick == null) {
            status = "No audio inputs found";
            return;
        }
        inputName = pick;
        final String chosen = pick;
        running = true;
        status = "Listening";
        thread = new Thread("Alchemy audio") {

            @Override
            public void run() {
                listen(chosen);
            }
        };
        thread.setDaemon(true);
        thread.start();
    }

    private synchronized void stop() {
        running = false;
        if (thread != null) {
            try {
                thread.join(500);
            } catch (InterruptedException ex) {
            }
            thread = null;
        }
        level = bass = high = 0;
        status = "Off";
    }

    private Mixer.Info find(String name) {
        for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
            if (mi.getName().equals(name)) {
                return mi;
            }
        }
        return null;
    }

    private void listen(String name) {
        TargetDataLine line = null;
        try {
            Mixer.Info mi = find(name);
            AudioFormat fmt = format();
            line = (TargetDataLine) AudioSystem.getMixer(mi).getLine(new DataLine.Info(TargetDataLine.class, fmt));
            line.open(fmt, 4096);
            line.start();

            byte[] buf = new byte[1024];             // 512 samples = 11.6 ms
            float[] samples = new float[512];
            while (running) {
                int n = line.read(buf, 0, buf.length);
                int count = n / 2;
                for (int i = 0; i < count; i++) {
                    samples[i] = ((buf[2 * i + 1] << 8) | (buf[2 * i] & 0xff)) / 32768f;
                }
                process(samples, count, System.currentTimeMillis());
            }
        } catch (Exception ex) {
            status = "Input unavailable: " + name;
            running = false;
        } finally {
            if (line != null) {
                line.stop();
                line.close();
            }
        }
    }


    // ---- Analysis state
    private float lp, hpPrev, hpOut;
    private float peak = 0.05f, bassPeak = 0.05f, highPeak = 0.05f;
    private float bassAvg;
    private final long[] beatTimes = new long[9];
    private int beatTimesCount;

    /** Analyse one block of mono samples (-1..1). Package-visible for testing. */
    void process(float[] samples, int count, long now) {
        if (count == 0) {
            return;
        }
        float lpA = (float) (1 - Math.exp(-2 * Math.PI * bassHz / RATE));
        float hpA = (float) Math.exp(-2 * Math.PI * 2500 / RATE);   // ~2.5 kHz high-pass
        float g = gain / 100f;
        double sum = 0, bsum = 0, hsum = 0;
        for (int i = 0; i < count; i++) {
            float s = samples[i] * g;
            lp += lpA * (s - lp);
            hpOut = hpA * (hpOut + s - hpPrev);
            hpPrev = s;
            sum += s * s;
            bsum += lp * lp;
            hsum += hpOut * hpOut;
        }
        float rms = (float) Math.sqrt(sum / count);
        float brms = (float) Math.sqrt(bsum / count);
        float hrms = (float) Math.sqrt(hsum / count);

        float l, b, h;
        if (autoGain) {
            // Peaks jump up instantly and relax slowly, so quiet and loud tracks both fill 0..1
            peak = Math.max(rms, peak * 0.9995f);
            bassPeak = Math.max(brms, bassPeak * 0.9995f);
            highPeak = Math.max(hrms, highPeak * 0.9995f);
            l = rms / Math.max(peak, 0.01f);
            b = brms / Math.max(bassPeak, 0.01f);
            h = hrms / Math.max(highPeak, 0.005f);
        } else {
            l = rms * 3f;
            b = brms * 4f;
            h = hrms * 8f;
        }
        l = Math.min(1f, l);
        b = Math.min(1f, b);
        h = Math.min(1f, h);

        // Smoothing: 0 = instant, 100 = very slow
        float k = 1f - smoothing / 105f;
        level += (l - level) * k;
        bass += (b - bass) * Math.min(1f, k * 1.5f);
        high += (h - high) * k;

        // Beat: bass jumps well above its recent average
        bassAvg += (b - bassAvg) * 0.05f;
        if (now < lastBeatTime) {
            lastBeatTime = 0;   // clock jumped backwards
        }
        float ratio = 2.0f - sensitivity / 100f * 0.9f;     // 2.0 (strict) .. 1.1 (eager)
        float floor = 0.5f - sensitivity / 100f * 0.35f;    // 0.5 .. 0.15
        if (b > floor && b > bassAvg * ratio && now - lastBeatTime > beatGapMs) {
            float strength = Math.min(1f, b / Math.max(bassAvg, 0.05f) / 3f);
            lastBeatTime = now;
            beatCount++;
            System.arraycopy(beatTimes, 0, beatTimes, 1, beatTimes.length - 1);
            beatTimes[0] = now;
            beatTimesCount = Math.min(beatTimesCount + 1, beatTimes.length);
            bpm = estimateBpm(beatTimes, beatTimesCount);
            for (BeatListener bl : beatListeners) {
                try {
                    bl.beat(beatCount, strength);
                } catch (Exception ex) {
                }
            }
        }
    }

    private static float estimateBpm(long[] times, int count) {
        if (count < 4) {
            return 0;
        }
        long[] gaps = new long[count - 1];
        for (int i = 0; i < count - 1; i++) {
            gaps[i] = times[i] - times[i + 1];
        }
        Arrays.sort(gaps);
        double median = gaps[gaps.length / 2];
        if (median <= 0) {
            return 0;
        }
        double b = 60000.0 / median;
        // Fold into the usual dance range
        while (b < 70) {
            b *= 2;
        }
        while (b > 190) {
            b /= 2;
        }
        return (float) b;
    }
}
