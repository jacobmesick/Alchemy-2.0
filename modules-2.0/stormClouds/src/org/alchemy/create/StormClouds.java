/*
 * Storm Clouds - a module for Kinseam (http://al.chemy.org)
 *
 * Draw and a bank of cumulus clouds billows up along your stroke: lumpy,
 * cauliflower-topped towers on flat dark bases, with paler tops. When the music plays,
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
    private int size = 55;       // cloud puff size
    private int storm = 50;      // how often clouds flash with the music
    private int flash = 70;      // how bright the flashes are
    private int bolts = 25;      // chance a flash drops a bolt, %
    private int boil = 12;       // slow churning of the billows
    private int puffy = 60;      // cauliflower detail on the tops
    private int rough = 35;      // noise on the billow edges
    private boolean flatBase = true;
    private static final int MAX_LIVE = 20;
    // layers: belly shadow, soft edge, body, core, tops, glow, bolt
    private static final int SHADOW = 0, HAZE = 1, EDGE = 2, BODY = 3, CORE = 4, TOPS = 5, GLOWOUT = 6, GLOW = 7, BOLT = 8, LAYERS = 9;

    private static final class Billow {

        float x, y, r, phase, base, seed;
        int puff;
        boolean sub;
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
        subToolBarSection.add(AlcSubControls.slider("Puffy", "Cauliflower billows on the cloud tops", 0, 100, puffy, new AlcSubControls.Setter() {

            public void set(int v) {
                puffy = v;
            }
        }));
        subToolBarSection.add(AlcSubControls.slider("Rough", "Noise on the cloud edges", 0, 100, rough, new AlcSubControls.Setter() {

            public void set(int v) {
                rough = v;
                for (Cloud c : live) {
                    c.dirty = true;
                }
            }
        }));
        subToolBarSection.add(AlcSubControls.toggle("Flat Base", "Cumulus clouds sit on a flat, darker base", flatBase, new AlcSubControls.Setter() {

            public void set(int v) {
                flatBase = v == 1;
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
        col[TOPS] = Color.getHSBColor(hsb[0], hsb[1] * 0.35f, Math.min(1, hsb[2] * 0.5f + 0.5f));
        col[GLOWOUT] = new Color(190, 186, 255);  // lightning light spreading through the cloud
        col[GLOW] = new Color(240, 238, 255);
        col[BOLT] = new Color(246, 244, 255);
        float[] alpha = {0.7f, 0.12f, 0.22f, 0.5f, 0.55f, 0.45f, 0f, 0f, 0f};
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

    /** One puff: a cumulus cluster - billows heaped up from a flat base, more and more piled on top */
    private void addPuff(Cloud c, float x, float y) {
        int idx = c.puffs.size();
        float s = size * (0.7f + rnd.nextFloat() * 0.6f);
        c.puffs.add(new float[]{x, y, s});
        float base = flatBase ? y + s * 0.3f : Float.MAX_VALUE;
        // congestus towers are common in cumulus: piles that grow up and get narrower
        boolean tower = rnd.nextFloat() < 0.3f;
        int n = tower ? 5 + rnd.nextInt(3) : 3 + rnd.nextInt(3);
        float lift = 0;
        List<Billow> mains = new ArrayList<Billow>();
        for (int i = 0; i < n; i++) {
            Billow b = new Billow();
            float ang = (float) (Math.PI + rnd.nextFloat() * Math.PI);
            float dist = s * (0.15f + rnd.nextFloat() * 0.6f);
            if (tower) {
                lift += s * (0.12f + rnd.nextFloat() * 0.14f);
            }
            b.x = x + (float) Math.cos(ang) * dist * 1.3f * (tower ? 1 - 0.04f * i : 1);
            b.y = y + (float) Math.sin(ang) * dist * 0.85f - lift;
            b.r = s * (0.34f + rnd.nextFloat() * 0.4f) * (tower ? 1.1f - 0.05f * i : 1);
            b.phase = rnd.nextFloat() * 6.283f;
            b.seed = rnd.nextFloat() * 500;
            // each billow's own underside is flattened, so the base stays smooth along the stroke
            b.base = flatBase ? Math.min(base, b.y + b.r * 0.55f) : base;
            b.puff = idx;
            c.billows.add(b);
            mains.add(b);
        }
        Billow belly = new Billow();
        belly.x = x + (rnd.nextFloat() - 0.5f) * s * 0.3f;
        belly.y = y + s * 0.1f;
        belly.r = s * 0.55f;
        belly.phase = rnd.nextFloat() * 6.283f;
        belly.seed = rnd.nextFloat() * 500;
        belly.base = base;
        belly.puff = idx;
        c.billows.add(belly);
        // cauliflower: small billows bubbling up round the top edge of each big one
        int subs = Math.round(puffy / 100f * 3);
        for (Billow m : mains) {
            for (int k = 0; k < subs; k++) {
                Billow sb = new Billow();
                float ang = (float) (Math.PI * (1.2 + rnd.nextFloat() * 0.6));   // the top of the dome
                float rr = m.r * (0.32f + rnd.nextFloat() * 0.22f);
                sb.x = m.x + (float) Math.cos(ang) * (m.r - rr * 0.6f);
                sb.y = m.y + (float) Math.sin(ang) * (m.r - rr * 0.6f);
                sb.r = rr;
                sb.phase = rnd.nextFloat() * 6.283f;
                sb.seed = rnd.nextFloat() * 500;
                sb.base = Float.MAX_VALUE;   // the cauliflower tops stay round
                sb.puff = idx;
                sb.sub = true;
                c.billows.add(sb);
            }
        }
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
            float rg = rough / 100f * 0.22f, sd = b.seed;
            if (!b.sub) {
                blob(p[SHADOW], bx + r * 0.06f, b.y + r * 0.3f, r * 0.9f, rg, sd, b.base + r * 0.12f);
                blob(p[HAZE], bx, b.y, r * 1.2f, rg * 1.3f, sd + 7, b.base + r * 0.08f);
            }
            blob(p[EDGE], bx, b.y, r * 1.06f, rg, sd + 3, b.base);
            blob(p[BODY], bx, b.y, r * 0.9f, rg, sd + 3, b.base);
            if (!b.sub) {
                blob(p[CORE], bx - r * 0.06f, b.y - r * 0.12f, r * 0.68f, rg, sd + 11, b.base - r * 0.15f);
            }
            blob(p[TOPS], bx - r * 0.14f, b.y - r * 0.32f, r * (b.sub ? 0.55f : 0.42f), rg, sd + 19, b.base - r * 0.3f);
            if (env > 0.01f && fp != null) {
                // light spreads through the billows near where it struck
                float d = (float) Math.hypot(bx - fp[0], b.y - fp[1]);
                float reach = fp[2] * (1.6f + 1.2f * c.flashStrength);
                if (d < reach) {
                    float k = 1 - d / reach;
                    blob(p[GLOWOUT], bx, b.y, r * (0.8f + 0.4f * k), rough / 100f * 0.22f, b.seed + 3, b.base);
                    if (k > 0.35f) {
                        blob(p[GLOW], bx, b.y - r * 0.1f, r * (0.3f + 0.5f * k), rough / 100f * 0.22f, b.seed + 5, b.base);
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

    /**
     * A lumpy billow: a circle whose edge is pushed in and out by noise, flattened
     * underneath at the cloud's base. All wound the same way so overlaps merge.
     */
    private static void blob(GeneralPath p, float x, float y, float r, float rough, float seed, float base) {
        if (y - r > base) {
            return;
        }
        int sides = r < 8 ? 10 : r < 30 ? 16 : 22;
        for (int k = 0; k < sides; k++) {
            double a = k * Math.PI * 2 / sides;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            float n = noise(ca * 1.7f + seed, sa * 1.7f + seed * 0.37f, 0.5f) + 0.5f * noise(ca * 4f + seed, sa * 4f, 2.5f);
            float rr = r * (1 + rough * n);
            float px = x + rr * ca, py = Math.min(base, y + rr * sa);
            if (k == 0) {
                p.moveTo(px, py);
            } else {
                p.lineTo(px, py);
            }
        }
        p.closePath();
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
    // ---------------------------------------------------- Perlin noise (3D)
    private static final int[] P = new int[512];

    static {
        Random r = new Random(1234);
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) {
            p[i] = i;
        }
        for (int i = 255; i > 0; i--) {
            int j = r.nextInt(i + 1), t = p[i];
            p[i] = p[j];
            p[j] = t;
        }
        for (int i = 0; i < 512; i++) {
            P[i] = p[i & 255];
        }
    }

    private static float fade(float t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static float lerp(float t, float a, float b) {
        return a + t * (b - a);
    }

    private static float grad(int h, float x, float y, float z) {
        h &= 15;
        float u = h < 8 ? x : y, v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }

    static float noise(float x, float y, float z) {
        int X = (int) Math.floor(x) & 255, Y = (int) Math.floor(y) & 255, Z = (int) Math.floor(z) & 255;
        x -= Math.floor(x);
        y -= Math.floor(y);
        z -= Math.floor(z);
        float u = fade(x), v = fade(y), w = fade(z);
        int A = P[X] + Y, AA = P[A] + Z, AB = P[A + 1] + Z, B = P[X + 1] + Y, BA = P[B] + Z, BB = P[B + 1] + Z;
        return lerp(w, lerp(v, lerp(u, grad(P[AA], x, y, z), grad(P[BA], x - 1, y, z)),
                lerp(u, grad(P[AB], x, y - 1, z), grad(P[BB], x - 1, y - 1, z))),
                lerp(v, lerp(u, grad(P[AA + 1], x, y, z - 1), grad(P[BA + 1], x - 1, y, z - 1)),
                lerp(u, grad(P[AB + 1], x, y - 1, z - 1), grad(P[BB + 1], x - 1, y - 1, z - 1))));
    }
}
