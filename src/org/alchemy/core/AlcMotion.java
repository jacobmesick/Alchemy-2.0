/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.GradientPaint;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.Timer;

/**
 * Canvas motion for Kinseam (toolbar > Motion): everything already drawn
 * slowly turns, zooms and drifts around the motion centre. The movement adds up
 * frame after frame, so older strokes have travelled further than new ones -
 * zoom in for a feedback tunnel, out for a vortex. The music speeds it up and
 * each kick gives it a push. Strokes a live brush is animating are left alone.
 * Freeze can also stop the motion (option), locking everything in place.
 */
public final class AlcMotion {

    private static final AlcMotion INSTANCE = new AlcMotion();

    public static AlcMotion get() {
        return INSTANCE;
    }

    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/motion");
    private boolean enabled = false;
    int spin, zoom, driftX, driftY, react, kick;
    boolean freezeStops, cull;
    private Timer timer;
    private long lastFrame;
    private int lastKick;
    private float kickBump;
    /** path each shape had after our last move: if a brush replaced it, the shape is live */
    private IdentityHashMap<AlcShape, GeneralPath> seen = new IdentityHashMap<AlcShape, GeneralPath>();
    private Runnable onChange;

    private AlcMotion() {
        spin = prefs.getInt("spin", 5);
        zoom = prefs.getInt("zoom", 5);
        driftX = prefs.getInt("driftX", 0);
        driftY = prefs.getInt("driftY", 0);
        react = prefs.getInt("react", 50);
        kick = prefs.getInt("kick", 30);
        freezeStops = prefs.getBoolean("freezeStops", true);
        cull = prefs.getBoolean("cull", true);
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                if (freezeStops && enabled) {
                    setEnabled(false);
                }
            }
        });
    }

    void save() {
        prefs.putInt("spin", spin);
        prefs.putInt("zoom", zoom);
        prefs.putInt("driftX", driftX);
        prefs.putInt("driftY", driftY);
        prefs.putInt("react", react);
        prefs.putInt("kick", kick);
        prefs.putBoolean("freezeStops", freezeStops);
        prefs.putBoolean("cull", cull);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean on) {
        enabled = on;
        if (on) {
            AlcAudio.get().use();
            lastKick = AlcAudio.get().getKickCount();
            seen.clear();
            if (timer == null) {
                timer = new AlcClockTimer(33, new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        step();
                    }
                });
            }
            lastFrame = System.currentTimeMillis();
            timer.start();
        } else if (timer != null) {
            timer.stop();
        }
        if (onChange != null) {
            onChange.run();
        }
    }

    void setOnChange(Runnable r) {
        onChange = r;
    }

    private void step() {
        AlcCanvas c = Alchemy.canvas;
        if (c == null) {
            return;
        }
        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        AlcAudio audio = AlcAudio.get();
        int k = audio.getKickCount();
        if (k != lastKick) {
            lastKick = k;
            kickBump = 1f;
        }
        kickBump *= (float) Math.exp(-dt * 6);
        // music makes it faster: 1x when quiet, up to 1 + 2*react when loud, plus kick pushes
        float boost = 1f + (react / 100f) * 2f * audio.getLevel() + (kick / 100f) * 4f * kickBump;
        double angle = Math.toRadians(spin * 0.25 * dt * boost);          // spin 100 = 25 deg/s
        // zoom 100 = x1.5 per second (before the music boost); negative zooms out
        double perSecond = zoom >= 0 ? 1 + zoom / 200.0 : 1 / (1 - zoom / 200.0);
        double factor = Math.pow(perSecond, dt * boost);
        float dx = driftX * 0.8f * dt * boost, dy = driftY * 0.8f * dt * boost;
        if (angle == 0 && factor == 1 && dx == 0 && dy == 0) {
            return;
        }
        Point2D.Float centre = centre(c);
        AffineTransform t = new AffineTransform();
        t.translate(centre.x + dx, centre.y + dy);
        t.rotate(angle);
        t.scale(factor, factor);
        t.translate(-centre.x, -centre.y);

        java.awt.Dimension size = c.getSize();
        Rectangle2D keep = new Rectangle2D.Double(-size.width * 3, -size.height * 3, size.width * 7, size.height * 7);
        IdentityHashMap<AlcShape, GeneralPath> next = new IdentityHashMap<AlcShape, GeneralPath>();
        List<AlcShape> gone = new ArrayList<AlcShape>();
        for (AlcShape s : c.shapes) {
            GeneralPath p = s.getPath();
            if (p == null) {
                continue;
            }
            GeneralPath before = seen.get(s);
            // a live brush gave this shape a new path since the last frame: leave it to the brush
            if (before != null && before != p) {
                next.put(s, p);
                continue;
            }
            // new shapes wait one frame, to see whether a brush animates them
            if (before == null && !seen.isEmpty()) {
                next.put(s, p);
                continue;
            }
            p.transform(t);
            if (s.hasSpine()) {
                for (Point2D.Float q : s.getSpine()) {
                    t.transform(q, q);
                }
            }
            GradientPaint gp = s.getGradientPaint();
            if (gp != null) {
                Point2D a = t.transform(gp.getPoint1(), null), b = t.transform(gp.getPoint2(), null);
                s.setGradientPaint(new GradientPaint((float) a.getX(), (float) a.getY(), gp.getColor1(),
                        (float) b.getX(), (float) b.getY(), gp.getColor2()));
            }
            // keep the same path object so brushes that hold it still see "their" shape
            s.setPath(p);
            next.put(s, s.getPath());
            if (cull) {
                Rectangle2D b = p.getBounds2D();
                if (!b.intersects(keep) || (b.getWidth() < 0.4 && b.getHeight() < 0.4 && factor < 1)) {
                    gone.add(s);
                }
            }
        }
        seen = next;
        if (!gone.isEmpty()) {
            AlcStrokeRecorder.removeShapes(gone);
        }
        c.requestRedraw();
    }

    private Point2D.Float centre(AlcCanvas c) {
        java.awt.Dimension size = c.getSize();
        return new Point2D.Float(size.width / 2f, size.height / 2f);
    }
}
