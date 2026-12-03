/*
 * Gradient Trail - a module for Alchemy (http://al.chemy.org)
 *
 * Speed-Shapes style strokes that age: the newest stroke is the Start colour,
 * and each older stroke steps along a gradient to the End colour. The last
 * few strokes fade out and the oldest is removed, leaving a living trail.
 * Optional Live mode keeps ageing the trail over time (in steps per minute,
 * so it can follow the BPM of the set).
 *
 * Audio (Alchemy 2.0): Beat steps the trail on every beat, Pulse flashes the
 * newest strokes on kicks, Shift drifts the colours with the music's energy,
 * and Swell stretches the stroke you are drawing with the bass.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import javax.swing.ImageIcon;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

public class GradientTrail extends AlcModule implements AlcConstants {

    // ---- Settings
    private Color startColor = new Color(255, 0, 0);
    private Color endColor = new Color(0, 60, 255);
    private int trailLength = 25;       // strokes kept
    private int fadeLength = 5;         // how many of the oldest strokes fade out
    private boolean rainbow = false;    // false: straight blend, true: around the colour wheel
    private boolean live = false;       // keep ageing over time
    private int rate = 120;             // live ageing, steps per minute (= BPM for one step per beat)
    private int multiplier = 15;        // Speed Shapes stretch
    private boolean freeform = true;
    // ---- Audio
    private boolean beatStep = false;   // age one step on every beat
    private int pulse = 0;              // 0-100: kicks flash the newest strokes
    private int shift = 0;              // 0-100: colours drift with the music
    private int swell = 0;              // 0-100: bass stretches the stroke being drawn
    private Timer audioTimer;
    private int lastBeat, lastKick;
    private float flash = 0f;           // 1 on a kick, decays
    private float hueDrift = 0f;        // turns of the colour wheel

    // ---- State
    private static class Stroke {
        final List<AlcShape> shapes;
        final int[] baseAlpha;
        float age = 0;

        Stroke(List<AlcShape> shapes) {
            this.shapes = shapes;
            baseAlpha = new int[shapes.size()];
            for (int i = 0; i < shapes.size(); i++) {
                baseAlpha[i] = shapes.get(i).getAlpha();
            }
        }
    }
    private final List<Stroke> trail = new ArrayList<Stroke>();   // newest first
    private Point oldP;
    private Timer liveTimer;
    private long lastTick;
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubButton startButton, endButton;

    public GradientTrail() {
    }

    @Override
    protected void setup() {
        // Freeze (Enter / MIDI / toolbar): bake current strokes - they keep their look and stop moving
        org.alchemy.core.AlcLive.get().addListener(new org.alchemy.core.AlcLive.Listener() {

            public void freeze() {
                trail.clear();
            }
        });
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        liveTimer = new Timer(50, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                tick();
            }
        });
        if (live) {
            startLive();
        }
        audioTimer = new Timer(33, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                audioTick();
            }
        });
        updateAudio();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
        if (live) {
            startLive();
        }
        updateAudio();
    }

    @Override
    protected void deselect() {
        // The trail freezes where it is while another brush is in use
        if (liveTimer != null) {
            liveTimer.stop();
        }
        if (audioTimer != null) {
            audioTimer.stop();
        }
    }

    @Override
    protected void cleared() {
        trail.clear();
    }

    // ---------------------------------------------------------------- UI

    private ImageIcon swatch(Color c) {
        BufferedImage img = new BufferedImage(14, 14, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(c);
        g.fillRect(0, 0, 14, 14);
        g.setColor(Color.DARK_GRAY);
        g.drawRect(0, 0, 13, 13);
        g.dispose();
        return new ImageIcon(img);
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);

        startButton = new AlcSubButton("Start", null);
        startButton.setIcon(swatch(startColor));
        startButton.setToolTipText("Set the newest stroke colour to Alchemy's current colour");
        startButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                startColor = opaque(canvas.getColor());
                startButton.setIcon(swatch(startColor));
                restyle();
            }
        });
        subToolBarSection.add(startButton);

        endButton = new AlcSubButton("End", null);
        endButton.setIcon(swatch(endColor));
        endButton.setToolTipText("Set the oldest stroke colour to Alchemy's current colour");
        endButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                endColor = opaque(canvas.getColor());
                endButton.setIcon(swatch(endColor));
                restyle();
            }
        });
        subToolBarSection.add(endButton);

        final AlcSubToggleButton rainbowButton = new AlcSubToggleButton("Rainbow", null);
        rainbowButton.setToolTipText("Off: blend straight between the colours. On: travel around the colour wheel");
        rainbowButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                rainbow = rainbowButton.isSelected();
                restyle();
            }
        });
        subToolBarSection.add(rainbowButton);

        final AlcSubSlider lengthSlider = new AlcSubSlider("Trail", 3, 60, trailLength);
        lengthSlider.setToolTipText("How many strokes the trail keeps");
        lengthSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                trailLength = lengthSlider.getValue();
                restyle();
            }
        });
        subToolBarSection.add(lengthSlider);

        final AlcSubSlider fadeSlider = new AlcSubSlider("Fade", 0, 30, fadeLength);
        fadeSlider.setToolTipText("How many of the oldest strokes fade out");
        fadeSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                fadeLength = fadeSlider.getValue();
                restyle();
            }
        });
        subToolBarSection.add(fadeSlider);

        final AlcSubToggleButton liveButton = new AlcSubToggleButton("Live", null);
        liveButton.setToolTipText("Keep ageing the trail over time, even when you stop drawing");
        liveButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                live = liveButton.isSelected();
                if (live) {
                    startLive();
                } else {
                    liveTimer.stop();
                }
            }
        });
        subToolBarSection.add(liveButton);

        final AlcSubSlider rateSlider = new AlcSubSlider("BPM", 10, 300, rate);
        rateSlider.setToolTipText("Live ageing speed: steps per minute (set to the track's BPM for one step per beat)");
        rateSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                rate = rateSlider.getValue();
            }
        });
        subToolBarSection.add(rateSlider);

        final AlcSubSlider speedSlider = new AlcSubSlider("Speed", 0, 35, multiplier);
        speedSlider.setToolTipText("How much fast movement stretches the stroke (as in Speed Shapes)");
        speedSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                multiplier = speedSlider.getValue();
            }
        });
        subToolBarSection.add(speedSlider);

        final AlcSubToggleButton lineStyleButton = new AlcSubToggleButton("Straight", null);
        lineStyleButton.setToolTipText("Straight line segments instead of curves");
        lineStyleButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                freeform = !lineStyleButton.isSelected();
            }
        });
        subToolBarSection.add(lineStyleButton);

        // ---- Audio
        final AlcSubToggleButton beatButton = new AlcSubToggleButton("Beat", null);
        beatButton.setToolTipText("Age the trail one step on every beat the Audio input hears");
        beatButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                beatStep = beatButton.isSelected();
                updateAudio();
            }
        });
        subToolBarSection.add(beatButton);

        final AlcSubSlider pulseSlider = new AlcSubSlider("Pulse", 0, 100, pulse);
        pulseSlider.setToolTipText("Kick drums flash the newest strokes bright and solid");
        pulseSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                pulse = pulseSlider.getValue();
                updateAudio();
            }
        });
        subToolBarSection.add(pulseSlider);

        final AlcSubSlider shiftSlider = new AlcSubSlider("Shift", 0, 100, shift);
        shiftSlider.setToolTipText("The gradient drifts round the colour wheel, faster when the music is loud");
        shiftSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                shift = shiftSlider.getValue();
                updateAudio();
            }
        });
        subToolBarSection.add(shiftSlider);

        final AlcSubSlider swellSlider = new AlcSubSlider("Swell", 0, 100, swell);
        swellSlider.setToolTipText("The bass stretches the stroke you are drawing");
        swellSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                swell = swellSlider.getValue();
                updateAudio();
            }
        });
        subToolBarSection.add(swellSlider);
    }

    /** Start or stop listening, depending on which audio controls are on */
    private void updateAudio() {
        if (audioTimer == null) {
            return;
        }
        boolean on = beatStep || pulse > 0 || shift > 0 || swell > 0;
        if (on) {
            audio.use();
            if (!audioTimer.isRunning()) {
                lastBeat = audio.getBeatCount();
                lastKick = audio.getKickCount();
                audioTimer.start();
            }
        } else {
            audioTimer.stop();
            if (flash != 0f) {
                flash = 0f;
                restyle();
            }
        }
    }

    private void audioTick() {
        boolean changed = false;
        int beats = audio.getBeatCount();
        int newBeats = beats - lastBeat;
        lastBeat = beats;
        if (beatStep && newBeats > 0 && !trail.isEmpty()) {
            for (Stroke st : trail) {
                st.age += Math.min(4, newBeats);
            }
            changed = true;
        }
        int kicks = audio.getKickCount();
        if (pulse > 0) {
            if (kicks != lastKick) {
                flash = 1f;
                changed = true;
            } else if (flash > 0.01f) {
                flash *= 0.82f;
                changed = true;
            } else if (flash != 0f) {
                flash = 0f;
                changed = true;
            }
        }
        lastKick = kicks;
        if (shift > 0) {
            float speed = shift / 100f * (0.0015f + 0.03f * audio.getLevel());
            hueDrift = (hueDrift + speed) % 1f;
            changed = true;
        }
        if (changed && !trail.isEmpty()) {
            restyle();
        }
    }

    private static Color opaque(Color c) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue());
    }

    // ----------------------------------------------------------- Drawing

    @Override
    public void mousePressed(MouseEvent e) {
        Point p = e.getPoint();
        AlcShape shape = new AlcShape(p);
        shape.setColor(startColor);
        canvas.createShapes.add(shape);
        canvas.redraw();
        oldP = p;
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (canvas.hasCreateShapes() && oldP != null) {
            Point p = e.getPoint();
            int speed = (Math.abs(p.x - oldP.x) + Math.abs(p.y - oldP.y)) / 2;
            double d = speed * multiplier;
            if (swell > 0) {
                d *= 1 + 3 * swell / 100f * audio.getBass();
            }
            double angle = Math.atan2(p.y - oldP.y, p.x - oldP.x);
            Point pt = new Point((int) (p.x + d * Math.cos(angle)), (int) (p.y + d * Math.sin(angle)));
            if (freeform) {
                canvas.getCurrentCreateShape().curveTo(pt);
            } else {
                canvas.getCurrentCreateShape().lineTo(pt);
            }
            canvas.redraw();
            oldP = p;
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        oldP = null;
        // Everything this stroke made (including shapes from Affects like Mirror)
        List<AlcShape> made = new ArrayList<AlcShape>(canvas.createShapes);
        made.addAll(canvas.affectShapes);
        canvas.commitShapes();
        if (made.isEmpty()) {
            return;
        }
        for (Stroke s : trail) {
            s.age += 1;
        }
        trail.add(0, new Stroke(made));
        restyle();
    }

    // ------------------------------------------------------------ Ageing

    private void startLive() {
        lastTick = System.currentTimeMillis();
        liveTimer.start();
    }

    private void tick() {
        long now = System.currentTimeMillis();
        float steps = (now - lastTick) / 60000f * rate;
        lastTick = now;
        if (trail.isEmpty() || steps <= 0) {
            return;
        }
        for (Stroke s : trail) {
            s.age += steps;
        }
        restyle();
    }

    /** Recolour, fade and prune the trail, then redraw the canvas. */
    private void restyle() {
        if (canvas == null) {
            return;
        }
        // Shapes that still exist on the canvas (undo or clear may have removed some)
        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.onCanvas();
        List<AlcShape> remove = new ArrayList<AlcShape>();
        Iterator<Stroke> it = trail.iterator();
        while (it.hasNext()) {
            Stroke st = it.next();
            boolean present = false;
            for (AlcShape s : st.shapes) {
                if (onCanvas.containsKey(s)) {
                    present = true;
                    break;
                }
            }
            if (!present) {
                it.remove();
                continue;
            }
            if (st.age >= trailLength) {
                remove.addAll(st.shapes);
                it.remove();
                continue;
            }
            float t = trailLength > 1 ? Math.min(1f, st.age / (trailLength - 1)) : 1f;
            Color c = blend(t);
            if (shift > 0 && hueDrift != 0f) {
                c = rotate(c, hueDrift);
            }
            float fade = fadeLength > 0 ? Math.min(1f, (trailLength - st.age) / fadeLength) : 1f;
            // Pulse: the newest strokes flash brightest, older ones less
            float f = pulse > 0 ? flash * pulse / 100f * Math.max(0f, 1f - st.age / Math.max(3f, trailLength * 0.5f)) : 0f;
            if (f > 0) {
                c = new Color(
                        Math.round(c.getRed() + (255 - c.getRed()) * f * 0.6f),
                        Math.round(c.getGreen() + (255 - c.getGreen()) * f * 0.6f),
                        Math.round(c.getBlue() + (255 - c.getBlue()) * f * 0.6f));
            }
            for (int i = 0; i < st.shapes.size(); i++) {
                AlcShape s = st.shapes.get(i);
                float a = st.baseAlpha[i] * fade;
                a += (255 - a) * f;
                s.setAlpha(Math.max(0, Math.min(255, Math.round(a))));
                s.setColor(c);
            }
        }
        if (!remove.isEmpty()) {
            IdentityHashMap<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
            for (AlcShape s : remove) {
                gone.put(s, Boolean.TRUE);
            }
            Iterator<AlcShape> si = canvas.shapes.iterator();
            while (si.hasNext()) {
                if (gone.containsKey(si.next())) {
                    si.remove();
                }
            }
        }
        canvas.requestRedraw();   // rebuild Alchemy's cached image with the new colours
    }

    private static Color rotate(Color c, float turns) {
        float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
        float h = hsb[0] + turns;
        return Color.getHSBColor(h - (float) Math.floor(h), hsb[1], hsb[2]);
    }

    private Color blend(float t) {
        if (!rainbow) {
            return new Color(
                    Math.round(startColor.getRed() + (endColor.getRed() - startColor.getRed()) * t),
                    Math.round(startColor.getGreen() + (endColor.getGreen() - startColor.getGreen()) * t),
                    Math.round(startColor.getBlue() + (endColor.getBlue() - startColor.getBlue()) * t));
        }
        float[] a = Color.RGBtoHSB(startColor.getRed(), startColor.getGreen(), startColor.getBlue(), null);
        float[] b = Color.RGBtoHSB(endColor.getRed(), endColor.getGreen(), endColor.getBlue(), null);
        // Travel forward around the wheel (red -> yellow -> green -> blue)
        float hb = b[0] < a[0] ? b[0] + 1f : b[0];
        float h = a[0] + (hb - a[0]) * t;
        return Color.getHSBColor(h - (float) Math.floor(h),
                a[1] + (b[1] - a[1]) * t,
                a[2] + (b[2] - a[2]) * t);
    }
}
