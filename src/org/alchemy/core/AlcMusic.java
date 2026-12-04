/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.Point2D;

/**
 * Kinseam: music for brushes that draw as you move the pen.
 *
 * A brush keeps one of these and asks it, while drawing, how much the sound should
 * swell the stroke (bass and the last kick), how far to push the line sideways (the live
 * waveform) and whether a new kick has just landed. It also adds the brush's two controls:
 * Music (on / off) and React (how strongly). All of it listens to the shared Audio input.
 */
public final class AlcMusic {

    private final AlcAudio audio = AlcAudio.get();
    private boolean on = true;
    private int react = 50;
    private int lastKick;
    private float[] wave;

    public AlcMusic() {
        lastKick = audio.getKickCount();
    }

    /** Add Music and React to a brush's settings */
    public void addTo(AlcToolBarSubSection section) {
        audio.use();
        section.add(AlcSubControls.toggle("Music", "Let the Audio input shape the stroke while you draw", on, new AlcSubControls.Setter() {

            public void set(int v) {
                on = v == 1;
                if (on) {
                    audio.use();
                }
            }
        }));
        section.add(AlcSubControls.slider("React", "How strongly the music shapes the stroke", 0, 100, react, new AlcSubControls.Setter() {

            public void set(int v) {
                react = v;
            }
        }));
    }

    /** 0..1, how much the music counts (0 when Music is off) */
    public float amount() {
        return on ? react / 100f : 0f;
    }

    /** Loudness now, 0..1 */
    public float level() {
        return on ? audio.getLevel() : 0f;
    }

    /** A flash after each kick, 1 falling to 0 in about half a second */
    public float kickPulse() {
        if (!on) {
            return 0;
        }
        long ms = audio.msSinceBeat();
        return ms > 2000 ? 0 : (float) Math.exp(-ms / 140.0);
    }

    /** Multiply a size by this: 1 with no music, up to about 1 + 2.7 x React on a loud kick */
    public float swell() {
        float r = amount();
        if (r <= 0) {
            return 1f;
        }
        return 1f + r * (1.5f * audio.getBass() + 1.2f * kickPulse());
    }

    /** true once for every new kick since the last call */
    public boolean kick() {
        int k = audio.getKickCount();
        boolean hit = k != lastKick;
        lastKick = k;
        return hit && on;
    }

    /** The sound wave right now, -1..1, louder music swinging further */
    public float wobble() {
        if (amount() <= 0) {
            return 0;
        }
        wave = audio.getWaveform(wave);
        float s = wave.length > 0 ? wave[wave.length - 1] : 0;
        return s * (0.4f + audio.getLevel());
    }

    /**
     * The pen point pushed sideways (across the direction of travel from prev) by the
     * sound wave - up to about 30 px at full React and full volume.
     */
    public Point2D.Float nudge(float x, float y, float prevX, float prevY) {
        float r = amount();
        if (r <= 0) {
            return new Point2D.Float(x, y);
        }
        float dx = x - prevX, dy = y - prevY;
        float len = (float) Math.hypot(dx, dy);
        if (len < 0.001f) {
            return new Point2D.Float(x, y);
        }
        float off = wobble() * 30f * r * (1f + kickPulse());
        return new Point2D.Float(x - dy / len * off, y + dx / len * off);
    }
}
