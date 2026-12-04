/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import javax.swing.Timer;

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

    /** The brush this belongs to - only its strokes are moved */
    private final AlcModule owner;
    /** Shapes already on the canvas that are not to be adopted again */
    private final IdentityHashMap<AlcShape, Boolean> known = new IdentityHashMap<AlcShape, Boolean>();
    private boolean wasActive;
    /** Finished strokes that dance, with their original outline */
    private final ArrayList<Live> live = new ArrayList<Live>();
    private Timer timer;
    private boolean restored = true;
    private float phase;
    private static final int MAX_LIVE = 1500;

    private static final class Live {

        final AlcShape shape;
        final GeneralPath base;
        final float cx, cy;
        final float seed;

        Live(AlcShape s, float seed) {
            shape = s;
            base = new GeneralPath(s.getPath());
            Rectangle b = base.getBounds();
            cx = (float) b.getCenterX();
            cy = (float) b.getCenterY();
            this.seed = seed;
        }
    }

    public AlcMusic(AlcModule owner) {
        this.owner = owner;
        lastKick = audio.getKickCount();
    }

    /** Start the loop that keeps this brush's finished strokes moving with the music */
    private void startLive() {
        if (timer != null) {
            return;
        }
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                // Freeze: strokes keep their current look and stop moving
                live.clear();
                known.clear();
                wasActive = false;
            }
        });
        timer = new Timer(33, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                try {
                    tick();
                } catch (Throwable t) {
                    // never let the animation take the app down
                }
            }
        });
        timer.start();
    }

    private boolean ownerActive() {
        AlcPlugins pl = Alchemy.plugins;
        return pl != null && pl.creates != null && pl.currentCreate < pl.creates.length
                && pl.creates[pl.currentCreate] == owner;
    }

    private void tick() {
        AlcCanvas c = Alchemy.canvas;
        if (c == null) {
            return;
        }
        // 1. Every shape that appears while this brush is in use is one of its strokes.
        //    Shapes still being drawn wait in createShapes; once committed they start moving.
        boolean active = ownerActive();
        IdentityHashMap<AlcShape, Boolean> onCanvas = new IdentityHashMap<AlcShape, Boolean>(c.shapes.size() * 2 + 16);
        for (AlcShape s : c.shapes) {
            onCanvas.put(s, Boolean.TRUE);
        }
        if (active && !wasActive) {
            known.clear();   // what was already there belongs to other brushes
            known.putAll(onCanvas);
        }
        wasActive = active;
        if (active) {
            for (AlcShape s : c.shapes) {
                if (known.put(s, Boolean.TRUE) == null && s.getPath() != null) {
                    live.add(new Live(s, (float) Math.random() * 6.283f));
                }
            }
            if (known.size() > onCanvas.size() * 2 + 500) {
                known.keySet().retainAll(onCanvas.keySet());
            }
        }
        while (live.size() > MAX_LIVE) {
            live.remove(0);   // the oldest settle where they are
        }
        if (live.isEmpty()) {
            return;
        }
        // 2. Forget strokes that were cleared or undone
        for (int i = live.size() - 1; i >= 0; i--) {
            if (!onCanvas.containsKey(live.get(i).shape)) {
                live.remove(i);
            }
        }
        float r = amount();
        if (r <= 0) {
            if (!restored) {
                for (Live l : live) {
                    l.shape.setPath(new GeneralPath(l.base));
                }
                restored = true;
                c.requestRedraw();
            }
            return;
        }
        restored = false;
        // 3. Move them: the bass and each kick swell them, the sound wave ripples along them
        float bass = audio.getBass(), lvl = audio.getLevel(), kick = kickPulse();
        phase += 0.25f + 1.5f * lvl;
        float grow = 1f + r * (0.45f * bass + 0.35f * kick);
        float ripple = r * (26f * lvl + 18f * kick);
        wave = audio.getWaveform(wave);
        float peak = 0.0001f;
        for (float v : wave) {
            peak = Math.max(peak, Math.abs(v));
        }
        for (Live l : live) {
            l.shape.setPath(move(l, grow, ripple, peak));
        }
        c.requestRedraw();
    }

    private GeneralPath move(Live l, float grow, float ripple, float peak) {
        GeneralPath out = new GeneralPath();
        float[] pt = new float[6];
        float px = Float.NaN, py = 0;
        int i = 0, n = wave.length;
        for (PathIterator it = l.base.getPathIterator(null); !it.isDone(); it.next()) {
            int type = it.currentSegment(pt);
            int count = type == PathIterator.SEG_CUBICTO ? 3 : type == PathIterator.SEG_QUADTO ? 2 : type == PathIterator.SEG_CLOSE ? 0 : 1;
            for (int k = 0; k < count; k++) {
                float x = pt[k * 2], y = pt[k * 2 + 1];
                float nx = 0, ny = 0;
                if (!Float.isNaN(px)) {
                    float dx = x - px, dy = y - py;
                    float len = (float) Math.hypot(dx, dy);
                    if (len > 0.001f) {
                        nx = -dy / len;
                        ny = dx / len;
                    }
                }
                px = x;
                py = y;
                // a travelling ripple shaped by the live sound wave
                float w = n > 0 ? wave[(i * 7) % n] / peak : 0;
                float off = ripple * (0.6f * w + 0.4f * (float) Math.sin(i * 0.35f + phase + l.seed));
                pt[k * 2] = l.cx + (x - l.cx) * grow + nx * off;
                pt[k * 2 + 1] = l.cy + (y - l.cy) * grow + ny * off;
                i++;
            }
            switch (type) {
                case PathIterator.SEG_MOVETO: out.moveTo(pt[0], pt[1]); break;
                case PathIterator.SEG_LINETO: out.lineTo(pt[0], pt[1]); break;
                case PathIterator.SEG_QUADTO: out.quadTo(pt[0], pt[1], pt[2], pt[3]); break;
                case PathIterator.SEG_CUBICTO: out.curveTo(pt[0], pt[1], pt[2], pt[3], pt[4], pt[5]); break;
                default: out.closePath();
            }
        }
        return out;
    }

    /** Add Music and React to a brush's settings */
    public void addTo(AlcToolBarSubSection section) {
        audio.use();
        startLive();
        section.add(AlcSubControls.toggle("Music", "Let the Audio input move your strokes", on, new AlcSubControls.Setter() {

            public void set(int v) {
                on = v == 1;
                if (on) {
                    audio.use();
                }
            }
        }));
        section.add(AlcSubControls.slider("React", "How strongly the strokes move with the music", 0, 100, react, new AlcSubControls.Setter() {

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
