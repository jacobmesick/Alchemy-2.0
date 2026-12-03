/*
 * Storm Clouds - a module for Kinseam (http://al.chemy.org)
 *
 * Draw and a bank of heavy storm clouds billows up along your stroke: soft,
 * layered puffs with darker bellies and paler tops. When the music plays,
 * lightning flickers inside them - a kick lights up one part of a cloud from
 * within, a snare another - with a quick double flicker like the real thing.
 * Now and then (Bolts) a jagged fork drops out of the cloud's belly.
 * The clouds slowly churn (Boil) while the music plays.
 * Freeze bakes the clouds as they are.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.Timer;
import org.alchemy.core.*;

public class StormClouds extends AlcModule implements AlcConstants {

    // ---- Settings
    private int size = 40;       // cloud puff size
    private int storm = 50;      // how often clouds flash with the music
    private int flash = 70;      // how bright the flashes are
    private int bolts = 25;      // chance a flash drops a bolt, %
    private int boil = 20;       // slow churning of the billows
    private static final int MAX_LIVE = 20;
    // layers: belly shadow, soft edge, body, core, tops, glow, bolt
    private static final int SHADOW = 0, HAZE = 1, EDGE = 2, BODY = 3, CORE = 4, TOPS = 5, GLOWOUT = 6, GLOW = 7, BOLT = 8, LAYERS = 9;

    private static final class Billow {

        float x, y, r, phase;
        int puff;
    }

    private static final class Cloud {

        final List<Billow> billows = new ArrayList<Billow>();
        final List<float[]> puffs = new ArrayList<float[]>();   // centre x, y, size
        final AlcShape[] shapes = new AlcShape[LAYERS];
        final int[] baseAlpha = new int[LAYERS];
        // the flash going on now
        float flashT = 99, flashStrength;
        int flashPuff = -1;
        float boltT = 99;
        float time;
        boolean dirty = true;
    }
    private final List<Cloud> live = new ArrayList<Cloud>();
    private Cloud drawing;
    private float lastX, lastY, carry;
    private final Random rnd = new Random();
    private Timer timer;
    private long lastFrame;
    private int lastKick, lastSnare;
    private AlcToolBarSubSection subToolBarSection;

    public StormClouds() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();
        lastKick = audio.getKickCount();
        lastSnare = audio.getSnareCount();
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                for (Cloud c : live) {
                    c.flashT = 99;
                    c.boltT = 99;
                    rebuild(c);
                }
                live.clear();
                canvas.requestRedraw();
            }
        });
        timer = new Timer(16, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                animate();
            }
        });
        lastFrame = System.currentTimeMillis();
        timer.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    @Override
    protected void cleared() {
        live.clear();
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        subToolBarSection.add(AlcSubControls.slider("Size", "Size of the cloud puffs, px", 8, 160, size, new AlcSubControls.Setter() {

            public void set(int v) {
                size = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Storm", "How often the clouds flash with the music", 0, 100, storm, new AlcSubControls.Setter() {

            public void set(int v) {
                storm = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Flash", "How bright the lightning inside the clouds is", 0, 100, flash, new AlcSubControls.Setter() {

            public void set(int v) {
                flash = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Bolts", "Chance a flash drops a bolt from the cloud, %", 0, 100, bolts, new AlcSubControls.Setter() {

            public void set(int v) {
                bolts = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Boil", "How much the billows churn while the music plays", 0, 100, boil, new AlcSubControls.Setter() {

            public void set(int v) {
                boil = v;
            }
        }));
    }

    // ------------------------------------------------------------ drawing

    @Override
    public void mousePressed(MouseEvent e) {
        Cloud c = new Cloud();
        Color base = canvas.getColor();
        int a = canvas.getAlpha();
        float[] hsb = Color.RGBtoHSB(base.getRed(), base.getGreen(), base.getBlue(), null);
        Color[] col = new Color[LAYERS];
        col[SHADOW] = Color.getHSBColor(hsb[0], hsb[1], hsb[2] * 0.35f);
        col[HAZE] = Color.getHSBColor(hsb[0], hsb[1], hsb[2] * 0.8f);
        col[EDGE] = Color.getHSBColor(hsb[0], hsb[1], hsb[2] * 0.85f);
        col[BODY] = base;
        col[CORE] = Color.getHSBColor(hsb[0], hsb[1] * 0.85f, Math.min(1, hsb[2] * 0.85f + 0.12f));
        col[TOPS] = Color.getHSBColor(hsb[0], hsb[1] * 0.45f, Math.min(1, hsb[2] * 0.55f + 0.42f));
        col[GLOWOUT] = new Color(190, 186, 255);  // lightning light spreading through the cloud
        col[GLOW] = new Color(240, 238, 255);
        col[BOLT] = new Color(246, 244, 255);
        float[] alpha = {0.6f, 0.12f, 0.22f, 0.5f, 0.55f, 0.3f, 0f, 0f, 0f};
        for (int k = 0; k < LAYERS; k++) {
            c.baseAlpha[k] = Math.round(a * alpha[k]);
            int style = k == BOLT ? STYLE_STROKE : STYLE_FILL;
            c.shapes[k] = new AlcShape(new GeneralPath(), col[k], c.baseAlpha[k], style, k == BOLT ? 2.2f : 1);
            canvas.createShapes.add(c.shapes[k]);
        }
        drawing = c;
        lastX = e.getX();
        lastY = e.getY();
        carry = 0;
        addPuff(c, lastX, lastY);
        rebuild(c);
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (drawing == null) {
            return;
        }
        float x = e.getX(), y = e.getY();
        float dx = x - lastX, dy = y - lastY, d = (float) Math.hypot(dx, dy);
        if (d < 1) {
            return;
        }
        float step = Math.max(4, size * 0.55f);
        float t = step - carry;
        while (t <= d) {
            addPuff(drawing, lastX + dx * t / d, lastY + dy * t / d);
            t += step;
        }
        carry = d - (t - step);
        lastX = x;
        lastY = y;
        rebuild(drawing);
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (drawing == null) {
            return;
        }
        live.add(drawing);
        drawing = null;
        canvas.commitShapes();
        while (live.size() > MAX_LIVE) {
            Cloud old = live.remove(0);
            old.flashT = 99;
            old.boltT = 99;
            rebuild(old);
        }
        canvas.redraw();
    }

    /** One puff: a cluster of billows, rounder and higher on top, flatter underneath */
    private void addPuff(Cloud c, float x, float y) {
        int idx = c.puffs.size();
        float s = size * (0.75f + rnd.nextFloat() * 0.5f);
        c.puffs.add(new float[]{x, y, s});
        // a tower now and then: billows stacked higher and higher, getting smaller
        boolean tower = rnd.nextFloat() < 0.3f;
        int n = tower ? 6 + rnd.nextInt(3) : 3 + rnd.nextInt(3);
        float lift = 0;
        for (int i = 0; i < n; i++) {
            Billow b = new Billow();
            float ang = (float) (Math.PI + rnd.nextFloat() * Math.PI);   // mostly upward
            float dist = s * (0.1f + rnd.nextFloat() * 0.5f);
            if (tower) {
                lift += s * (0.12f + rnd.nextFloat() * 0.18f);
            }
            b.x = x + (float) Math.cos(ang) * dist * 1.2f;
            b.y = y + (float) Math.sin(ang) * dist * 0.9f - lift;
            b.r = s * (0.3f + rnd.nextFloat() * 0.4f) * (tower ? 1 - 0.06f * i : 1);
            b.phase = rnd.nextFloat() * 6.283f;
            b.puff = idx;
            c.billows.add(b);
        }
        // a flatter, wider belly under the puff
        Billow belly = new Billow();
        belly.x = x + (rnd.nextFloat() - 0.5f) * s * 0.3f;
        belly.y = y + s * 0.15f;
        belly.r = s * 0.5f;
        belly.phase = rnd.nextFloat() * 6.283f;
        belly.puff = idx;
        c.billows.add(belly);
        c.dirty = true;
    }

    // ------------------------------------------------------------ storm

    private void animate() {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        int k = audio.getKickCount(), sn = audio.getSnareCount();
        boolean kick = k != lastKick, snare = sn != lastSnare;
        lastKick = k;
        lastSnare = sn;
        if (live.isEmpty()) {
            return;
        }
        float level = audio.getLevel();
        boolean playing = level > 0.02f || kick || snare;
        IdentityHashMap<AlcShape, Boolean> on = AlcStrokeRecorder.onCanvas();
        float p = storm / 100f;
        boolean changed = false;
        Iterator<Cloud> it = live.iterator();
        while (it.hasNext()) {
            Cloud c = it.next();
            if (!on.containsKey(c.shapes[BODY])) {
                it.remove();
                continue;
            }
            // which hits light this cloud: kicks strongly, snares softer, loud passages flicker
            if (kick && rnd.nextFloat() < 0.25f + 0.75f * p) {
                strike(c, 1f);
            } else if (snare && rnd.nextFloat() < 0.15f + 0.6f * p) {
                strike(c, 0.65f);
            } else if (level > 0.5f && rnd.nextFloat() < p * 0.02f) {
                strike(c, 0.4f);
            }
            boolean active = c.flashT < 0.6f || c.boltT < 0.3f;
            c.flashT += dt;
            c.boltT += dt;
            if (playing && boil > 0) {
                c.time += dt * (0.4f + level);
                c.dirty = true;
            }
            if (active || c.dirty) {
                rebuild(c);
                changed = true;
            }
        }
        if (changed) {
            canvas.requestRedraw();
        }
    }

    private void strike(Cloud c, float strength) {
        if (c.puffs.isEmpty()) {
            return;
        }
        c.flashT = 0;
        c.flashStrength = strength;
        c.flashPuff = rnd.nextInt(c.puffs.size());
        if (rnd.nextFloat() * 100 < bolts * strength) {
            c.boltT = 0;
            buildBolt(c);
        }
    }

    /** Lightning's double flicker: a bright strike, a dip, a second smaller flash, then gone */
    private static float envelope(float t) {
        if (t < 0 || t > 0.6f) {
            return 0;
        }
        float a = (float) Math.exp(-t * 14);
        float b = t > 0.09f ? 0.6f * (float) Math.exp(-(t - 0.09f) * 10) : 0;
        return Math.min(1, a + b);
    }

    private void buildBolt(Cloud c) {
        float[] p = c.puffs.get(c.flashPuff);
        float x = p[0] + (rnd.nextFloat() - 0.5f) * p[2] * 0.4f, y = p[1] + p[2] * 0.45f;
        float len = p[2] * (1.5f + rnd.nextFloat() * 2.5f);
        GeneralPath g = new GeneralPath();
        g.moveTo(x, y);
        float cx = x, cy = y, drift = (rnd.nextFloat() - 0.5f) * 0.8f;
        int seg = 7 + rnd.nextInt(5);
        for (int i = 1; i <= seg; i++) {
            cx += (drift + (rnd.nextFloat() - 0.5f) * 1.6f) * len / seg;
            cy += len / seg * (0.7f + rnd.nextFloat() * 0.6f);
            g.lineTo(cx, cy);
            if (rnd.nextFloat() < 0.25f) {
                // a short fork
                float fx = cx, fy = cy;
                g.moveTo(fx, fy);
                for (int j = 0; j < 3; j++) {
                    fx += (rnd.nextFloat() - 0.3f) * len / seg * (rnd.nextBoolean() ? 1 : -1);
                    fy += len / seg * 0.6f;
                    g.lineTo(fx, fy);
                }
                g.moveTo(cx, cy);
            }
        }
        c.shapes[BOLT].setPath(g);
    }

    private void rebuild(Cloud c) {
        c.dirty = false;
        float boilAmt = boil / 100f;
        GeneralPath[] p = new GeneralPath[LAYERS];
        for (int k = 0; k < BOLT; k++) {
            p[k] = new GeneralPath(GeneralPath.WIND_NON_ZERO, c.billows.size() * 14);
        }
        // light comes from above: billows higher in the cloud are drawn lighter (tops), lower ones darker
        float env = envelope(c.flashT) * c.flashStrength;
        float[] fp = c.flashPuff >= 0 && c.flashPuff < c.puffs.size() ? c.puffs.get(c.flashPuff) : null;
        for (Billow b : c.billows) {
            float churn = 1 + boilAmt * 0.12f * (float) Math.sin(c.time * 1.3f + b.phase);
            float bx = b.x + boilAmt * 3 * (float) Math.sin(c.time * 0.7f + b.phase * 2);
            float r = b.r * churn;
            circle(p[SHADOW], bx + r * 0.06f, b.y + r * 0.3f, r * 0.9f);
            circle(p[HAZE], bx, b.y, r * 1.22f);
            circle(p[EDGE], bx, b.y, r * 1.06f);
            circle(p[BODY], bx, b.y, r * 0.9f);
            circle(p[CORE], bx - r * 0.06f, b.y - r * 0.12f, r * 0.68f);
            circle(p[TOPS], bx - r * 0.14f, b.y - r * 0.32f, r * 0.42f);
            if (env > 0.01f && fp != null) {
                // light spreads through the billows near where it struck
                float d = (float) Math.hypot(bx - fp[0], b.y - fp[1]);
                float reach = fp[2] * (1.6f + 1.2f * c.flashStrength);
                if (d < reach) {
                    float k = 1 - d / reach;
                    circle(p[GLOWOUT], bx, b.y, r * (0.8f + 0.4f * k));
                    if (k > 0.35f) {
                        circle(p[GLOW], bx, b.y - r * 0.1f, r * (0.3f + 0.5f * k));
                    }
                }
            }
        }
        for (int k = 0; k < BOLT; k++) {
            c.shapes[k].setPath(p[k]);
        }
        int a = canvas.getAlpha();
        float bright = flash / 100f;
        c.shapes[GLOWOUT].setAlpha(Math.max(0, Math.min(255, Math.round(255 * bright * env * 0.35f))));
        c.shapes[GLOW].setAlpha(Math.max(0, Math.min(255, Math.round(255 * bright * env * 0.8f))));
        // the whole cloud brightens a touch when it flashes
        c.shapes[TOPS].setAlpha(Math.min(255, Math.round(c.baseAlpha[TOPS] * (1 + 2.5f * env * bright))));
        float be = c.boltT < 0.3f ? envelope(c.boltT) : 0;
        c.shapes[BOLT].setAlpha(Math.max(0, Math.min(255, Math.round(255 * be))));
        if (be <= 0) {
            c.shapes[BOLT].setPath(new GeneralPath());
        }
    }

    /** A many-sided polygon circle; all wound the same way so overlaps merge */
    private static void circle(GeneralPath p, float x, float y, float r) {
        int sides = r < 8 ? 12 : r < 30 ? 18 : 24;
        p.moveTo(x + r, y);
        for (int k = 1; k < sides; k++) {
            double a = k * Math.PI * 2 / sides;
            p.lineTo(x + r * (float) Math.cos(a), y + r * (float) Math.sin(a));
        }
        p.closePath();
    }
}
