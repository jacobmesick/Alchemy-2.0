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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;

/**
 * Kinseam: the frequency bands the audio engine listens to - Bass, Kick, Snare, Hat and Highs -
 * each with its own range and (for the drums) sensitivity and gap between hits. Shown and
 * dragged in the Audio panel, set all at once by genre presets, saved between runs.
 */
public final class AlcAudioBands {

    public static final int BASS = 0, KICK = 1, SNARE = 2, HAT = 3, HIGHS = 4, COUNT = 5;
    public static final String[] NAMES = {"Bass", "Kick", "Snare", "Hat", "Highs"};
    public static final boolean[] DRUM = {false, true, true, true, false};
    public static final float MIN_HZ = 20, MAX_HZ = 20000;

    /** One band's settings */
    public static final class Band {

        public volatile float lo, hi;
        /** 0..100, higher catches more hits (drums only) */
        public volatile int sensitivity;
        /** Shortest time between two hits, ms (drums only) */
        public volatile int gap;

        Band(float lo, float hi, int sensitivity, int gap) {
            this.lo = lo;
            this.hi = hi;
            this.sensitivity = sensitivity;
            this.gap = gap;
        }
    }

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/audio/bands");
    private static final Preferences SAVED = Preferences.userRoot().node("org/alchemy/audio/presets");

    public final Band[] bands = new Band[COUNT];
    private volatile String preset;
    private volatile int smoothing;
    private final List<Runnable> listeners = new java.util.concurrent.CopyOnWriteArrayList<Runnable>();

    // ------------------------------------------------------------------ presets
    // Each: bass lo,hi | kick lo,hi,sens,gap | snare lo,hi,sens,gap | hat lo,hi,sens,gap | highs lo | smoothing
    private static final Map<String, float[]> PRESETS = new LinkedHashMap<String, float[]>();

    static {
        PRESETS.put("All-round", new float[]{20, 140, 40, 140, 55, 180, 1500, 6000, 55, 110, 7000, 16000, 55, 55, 2500, 30});
        PRESETS.put("Techno / House", new float[]{20, 120, 40, 110, 60, 170, 1500, 6000, 50, 120, 7000, 16000, 65, 50, 3000, 20});
        PRESETS.put("Dubstep", new float[]{20, 90, 30, 90, 45, 280, 1200, 5000, 60, 220, 7000, 16000, 50, 70, 2500, 35});
        PRESETS.put("Drum & Bass", new float[]{20, 110, 40, 120, 60, 110, 1500, 6500, 65, 90, 7000, 16000, 60, 45, 3000, 15});
        PRESETS.put("Hip-hop / Rap", new float[]{20, 100, 30, 100, 45, 250, 1200, 5000, 55, 150, 6500, 16000, 55, 60, 2500, 35});
        PRESETS.put("R&B", new float[]{20, 120, 35, 110, 45, 260, 1200, 5000, 50, 160, 6500, 15000, 45, 70, 2500, 55});
        PRESETS.put("Rock", new float[]{40, 160, 50, 150, 55, 160, 200, 5000, 60, 110, 6000, 16000, 50, 60, 2500, 25});
        PRESETS.put("Pop", new float[]{20, 140, 40, 130, 55, 180, 1500, 6000, 55, 120, 7000, 16000, 55, 55, 2500, 35});
    }

    private static AlcAudioBands instance;

    public static synchronized AlcAudioBands get() {
        if (instance == null) {
            instance = new AlcAudioBands();
        }
        return instance;
    }

    private AlcAudioBands() {
        float[] d = PRESETS.get("All-round");
        // older settings carry over: Beat sensitivity, Beat gap and Bass range
        Preferences old = Preferences.userRoot().node("org/alchemy/audio");
        bands[BASS] = new Band(d[0], old.getInt("bassHz", (int) d[1]), 0, 0);
        bands[KICK] = new Band(d[2], d[3], old.getInt("sensitivity", (int) d[4]), old.getInt("beatGap", (int) d[5]));
        bands[SNARE] = new Band(d[6], d[7], (int) d[8], (int) d[9]);
        bands[HAT] = new Band(d[10], d[11], (int) d[12], (int) d[13]);
        bands[HIGHS] = new Band(d[14], MAX_HZ, 0, 0);
        smoothing = old.getInt("smoothing", (int) d[15]);
        for (int i = 0; i < COUNT; i++) {
            String k = key(i);
            Band b = bands[i];
            b.lo = PREFS.getFloat(k + ".lo", b.lo);
            b.hi = PREFS.getFloat(k + ".hi", b.hi);
            b.sensitivity = PREFS.getInt(k + ".sens", b.sensitivity);
            b.gap = PREFS.getInt(k + ".gap", b.gap);
        }
        smoothing = PREFS.getInt("smoothing", smoothing);
        preset = PREFS.get("preset", "All-round");
    }

    private static String key(int band) {
        return NAMES[band].toLowerCase();
    }

    // ------------------------------------------------------------------ changes

    public void addListener(Runnable r) {
        listeners.add(r);
    }

    private void changed() {
        for (Runnable r : listeners) {
            r.run();
        }
    }

    private void save(int i) {
        String k = key(i);
        Band b = bands[i];
        PREFS.putFloat(k + ".lo", b.lo);
        PREFS.putFloat(k + ".hi", b.hi);
        PREFS.putInt(k + ".sens", b.sensitivity);
        PREFS.putInt(k + ".gap", b.gap);
    }

    /** Set a band's range (Hz). Moving a band makes the preset Custom. */
    public void setRange(int i, float lo, float hi) {
        lo = Math.max(MIN_HZ, Math.min(lo, MAX_HZ / 1.2f));
        hi = Math.max(lo * 1.2f, Math.min(hi, MAX_HZ));
        if (i == HIGHS) {
            hi = MAX_HZ;
        }
        bands[i].lo = lo;
        bands[i].hi = hi;
        save(i);
        setPresetName("Custom");
    }

    public void setSensitivity(int i, int v) {
        bands[i].sensitivity = Math.max(0, Math.min(100, v));
        save(i);
        setPresetName("Custom");
    }

    public void setGap(int i, int ms) {
        bands[i].gap = Math.max(30, Math.min(1000, ms));
        save(i);
        setPresetName("Custom");
    }

    public int getSmoothing() {
        return smoothing;
    }

    public void setSmoothing(int v) {
        smoothing = Math.max(0, Math.min(100, v));
        PREFS.putInt("smoothing", smoothing);
        setPresetName("Custom");
    }

    private void setPresetName(String name) {
        if (!name.equals(preset)) {
            preset = name;
            PREFS.put("preset", name);
        }
        changed();
    }

    public String getPreset() {
        return preset;
    }

    /** Built-in presets, then the user's own, then Custom */
    public List<String> presetNames() {
        List<String> out = new ArrayList<String>(PRESETS.keySet());
        try {
            for (String k : SAVED.keys()) {
                if (!out.contains(k)) {
                    out.add(k);
                }
            }
        } catch (Exception ex) {
        }
        out.add("Custom");
        return out;
    }

    /** Apply a preset by name (Custom keeps the current bands) */
    public void applyPreset(String name) {
        float[] p = PRESETS.get(name);
        if (p == null) {
            String s = SAVED.get(name, null);
            if (s != null) {
                p = parse(s);
            }
        }
        if (p == null || p.length < 16) {
            setPresetName(name == null ? "Custom" : name);
            return;
        }
        bands[BASS].lo = p[0];
        bands[BASS].hi = p[1];
        set(bands[KICK], p, 2);
        set(bands[SNARE], p, 6);
        set(bands[HAT], p, 10);
        bands[HIGHS].lo = p[14];
        bands[HIGHS].hi = MAX_HZ;
        smoothing = (int) p[15];
        for (int i = 0; i < COUNT; i++) {
            save(i);
        }
        PREFS.putInt("smoothing", smoothing);
        preset = name;
        PREFS.put("preset", name);
        changed();
    }

    private static void set(Band b, float[] p, int o) {
        b.lo = p[o];
        b.hi = p[o + 1];
        b.sensitivity = (int) p[o + 2];
        b.gap = (int) p[o + 3];
    }

    /** Save the current bands as the user's own preset */
    public void savePreset(String name) {
        name = name.trim();
        if (name.length() == 0 || name.equals("Custom")) {
            return;
        }
        float[] p = {bands[BASS].lo, bands[BASS].hi,
            bands[KICK].lo, bands[KICK].hi, bands[KICK].sensitivity, bands[KICK].gap,
            bands[SNARE].lo, bands[SNARE].hi, bands[SNARE].sensitivity, bands[SNARE].gap,
            bands[HAT].lo, bands[HAT].hi, bands[HAT].sensitivity, bands[HAT].gap,
            bands[HIGHS].lo, smoothing};
        StringBuilder sb = new StringBuilder();
        for (float v : p) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(v);
        }
        SAVED.put(name, sb.toString());
        preset = name;
        PREFS.put("preset", name);
        changed();
    }

    public boolean isBuiltIn(String name) {
        return PRESETS.containsKey(name);
    }

    public void deletePreset(String name) {
        SAVED.remove(name);
        if (name.equals(preset)) {
            setPresetName("Custom");
        }
    }

    private static float[] parse(String s) {
        try {
            String[] parts = s.split(",");
            float[] p = new float[parts.length];
            for (int i = 0; i < parts.length; i++) {
                p[i] = Float.parseFloat(parts[i].trim());
            }
            return p;
        } catch (Exception ex) {
            return null;
        }
    }

    /** "40-120 Hz", "2.5k-20k Hz" */
    public static String rangeText(Band b) {
        return hz(b.lo) + "\u2013" + hz(b.hi) + " Hz";
    }

    public static String hz(float f) {
        if (f >= 1000) {
            float k = f / 1000f;
            return (k >= 10 || Math.abs(k - Math.round(k)) < 0.05f) ? Math.round(k) + "k" : String.format("%.1fk", k);
        }
        return String.valueOf(Math.round(f));
    }
}
