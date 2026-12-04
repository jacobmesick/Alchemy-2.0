/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import javax.swing.ImageIcon;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

/**
 * Kinseam: Spin Shapes. Draw a stroke; when the pen lifts it takes one colour from a
 * Start-End gradient and starts spinning around a pivot (set with Set Pivot, or each
 * stroke's own centre) at a random speed between Min and Max. A brighter outline sits on
 * top. With Music on (Audio panel > This brush) the music drives the spin speed and the
 * outline's lightness and thickness.
 */
public class SpinShapes extends AlcModule implements AlcConstants {

    private final AlcMusic music = new AlcMusic(this).ownMotion();
    private final Random random = new Random();

    // settings
    private Color startColor = new Color(255, 0, 77);
    private Color endColor = new Color(0, 162, 255);
    private boolean rainbow = false;
    private boolean step = false;
    private float stepAt = 0;
    private int minSpin = 0, maxSpin = 120;     // degrees per second
    private boolean bothWays = true;
    private boolean ownCentre = false;
    private int lightness = 40;                  // outline: % of the way to white
    private int thickness = 3;                   // outline width, px
    private boolean settingPivot = false;
    private Point pivot;                         // null = centre of the canvas

    /** One finished stroke and its outline, spinning */
    private static final class Spinner {

        final List<AlcShape> fills = new ArrayList<AlcShape>();
        final List<GeneralPath> fillBase = new ArrayList<GeneralPath>();
        final List<AlcShape> lines = new ArrayList<AlcShape>();
        final List<GeneralPath> lineBase = new ArrayList<GeneralPath>();
        final Color colour;
        float px, py;
        /** the stroke's own centre and ripple seed, for the music's swell and ripple */
        float cx, cy, seed;
        double angle;
        final double speed;                      // degrees per second, signed

        Spinner(Color colour, double speed) {
            this.colour = colour;
            this.speed = speed;
        }
    }
    private final List<Spinner> spinners = new ArrayList<Spinner>();
    private Timer timer;
    private long lastTick;
    private Point oldP;
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubButton startButton, endButton, pivotButton;

    public SpinShapes() {
    }

    @Override
    protected void setup() {
        AlcLive.get().addListener(new AlcLive.Listener() {

            public void freeze() {
                // Freeze: the strokes stay where they are and stop spinning
                spinners.clear();
            }
        });
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        timer = new Timer(16, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                try {
                    tick();
                } catch (Throwable t) {
                    // never let the animation take the app down
                }
            }
        });
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    @Override
    protected void cleared() {
        spinners.clear();
    }

    // ------------------------------------------------------------ drawing

    @Override
    public void mousePressed(MouseEvent e) {
        Point p = e.getPoint();
        if (settingPivot) {
            pivot = p;
            settingPivot = false;
            pivotButton.setText("Set Pivot (" + p.x + ", " + p.y + ")");
            return;
        }
        AlcShape shape = new AlcShape(p);
        canvas.createShapes.add(shape);
        canvas.redraw();
        oldP = p;
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (oldP != null && canvas.hasCreateShapes()) {
            Point p = e.getPoint();
            canvas.getCurrentCreateShape().curveTo(p);
            canvas.redraw();
            oldP = p;
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (oldP == null) {
            return;
        }
        oldP = null;
        List<AlcShape> made = new ArrayList<AlcShape>(canvas.createShapes);
        made.addAll(canvas.affectShapes);
        canvas.commitShapes();
        if (made.isEmpty()) {
            return;
        }
        // the whole stroke takes one colour from the gradient
        Color c = pickColour();
        double speed = minSpin + random.nextDouble() * Math.max(0, maxSpin - minSpin);
        if (bothWays && random.nextBoolean()) {
            speed = -speed;
        }
        Spinner s = new Spinner(c, speed);
        Rectangle box = null;
        for (AlcShape sh : made) {
            if (sh.getPath() == null) {
                continue;
            }
            sh.setColor(c);
            s.fills.add(sh);
            s.fillBase.add(new GeneralPath(sh.getPath()));
            Rectangle b = sh.getPath().getBounds();
            box = box == null ? b : box.union(b);
            // the brighter outline, on top
            AlcShape line = new AlcShape(new GeneralPath(sh.getPath()), outlineColour(c, lightness), canvas.getAlpha(), STYLE_STROKE, Math.max(0.5f, thickness));
            if (thickness <= 0) {
                line.setAlpha(0);
            }
            int at = canvas.shapes.indexOf(sh);
            canvas.shapes.add(at < 0 ? canvas.shapes.size() : at + 1, line);
            s.lines.add(line);
            s.lineBase.add(new GeneralPath(line.getPath()));
        }
        if (s.fills.isEmpty()) {
            return;
        }
        Rectangle sb = box == null ? new Rectangle(0, 0, 1, 1) : box;
        s.cx = (float) sb.getCenterX();
        s.cy = (float) sb.getCenterY();
        s.seed = random.nextFloat() * 6.283f;
        if (ownCentre || box == null) {
            Rectangle b = box == null ? new Rectangle(0, 0, 1, 1) : box;
            s.px = (float) b.getCenterX();
            s.py = (float) b.getCenterY();
        } else {
            Point pv = pivot();
            s.px = pv.x;
            s.py = pv.y;
        }
        spinners.add(s);
        if (!timer.isRunning()) {
            lastTick = System.currentTimeMillis();
            timer.start();
        }
        canvas.redraw();
    }

    private Point pivot() {
        if (pivot != null) {
            return pivot;
        }
        return new Point(canvas.getWidth() / 2, canvas.getHeight() / 2);
    }

    // ------------------------------------------------------------ colour

    private Color pickColour() {
        float t;
        if (step) {
            t = stepAt;
            stepAt += 0.125f;
            if (stepAt > 1.0001f) {
                stepAt = 0;
            }
        } else {
            t = random.nextFloat();
        }
        return gradient(t);
    }

    private Color gradient(float t) {
        if (rainbow) {
            float[] a = Color.RGBtoHSB(startColor.getRed(), startColor.getGreen(), startColor.getBlue(), null);
            float[] b = Color.RGBtoHSB(endColor.getRed(), endColor.getGreen(), endColor.getBlue(), null);
            float h = a[0] + (b[0] - a[0]) * t;
            return Color.getHSBColor((h % 1f + 1f) % 1f, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t);
        }
        return new Color(
                Math.round(startColor.getRed() + (endColor.getRed() - startColor.getRed()) * t),
                Math.round(startColor.getGreen() + (endColor.getGreen() - startColor.getGreen()) * t),
                Math.round(startColor.getBlue() + (endColor.getBlue() - startColor.getBlue()) * t));
    }

    /** The colour moved a percentage of the way to white */
    private static Color outlineColour(Color c, float pct) {
        float k = Math.max(0, Math.min(100, pct)) / 100f;
        return new Color(
                Math.round(c.getRed() + (255 - c.getRed()) * k),
                Math.round(c.getGreen() + (255 - c.getGreen()) * k),
                Math.round(c.getBlue() + (255 - c.getBlue()) * k));
    }

    // ------------------------------------------------------------ spinning

    private void tick() {
        long now = System.currentTimeMillis();
        double dt = Math.min(0.1, (now - lastTick) / 1000.0);
        lastTick = now;
        if (spinners.isEmpty()) {
            timer.stop();
            return;
        }
        // forget strokes that were undone or cleared
        IdentityHashMap<AlcShape, Boolean> on = new IdentityHashMap<AlcShape, Boolean>(canvas.shapes.size() * 2 + 16);
        for (AlcShape s : canvas.shapes) {
            on.put(s, Boolean.TRUE);
        }
        for (int i = spinners.size() - 1; i >= 0; i--) {
            if (!on.containsKey(spinners.get(i).fills.get(0))) {
                spinners.remove(i);
            }
        }
        // the music: React blends from a steady spin (0) to one driven by the music (100)
        // The music: React blends from a steady spin (0) to one the music drives (100).
        // e = how hard the music hits right now: the listened band, or a hit's flash, whichever is bigger.
        // Quiet: the strokes stop (at React 100). Each hit: a burst up to ~5x the speed, a bright flash
        // and a thicker outline.
        float r = music.amount();
        float e = Math.max(music.drive(), music.kickPulse());
        double speedFactor = 1 + r * ((5.0 * e) - 1);   // React 100 and silence: still
        float light = Math.min(100f, lightness + r * e * 100f);
        float width = thickness * (1 + r * e * 3f) + r * e * 6f;
        music.frame();   // this frame's swell and ripple (the jump and bump)
        for (Spinner s : spinners) {
            s.angle += s.speed * dt * speedFactor;
            AffineTransform t = AffineTransform.getRotateInstance(Math.toRadians(s.angle), s.px, s.py);
            for (int i = 0; i < s.fills.size(); i++) {
                GeneralPath p = music.dance(s.fillBase.get(i), s.cx, s.cy, s.seed);
                p.transform(t);
                s.fills.get(i).setPath(p);
            }
            Color oc = outlineColour(s.colour, light);
            for (int i = 0; i < s.lines.size(); i++) {
                AlcShape line = s.lines.get(i);
                GeneralPath p = music.dance(s.lineBase.get(i), s.cx, s.cy, s.seed);
                p.transform(t);
                line.setPath(p);
                line.setColor(oc);
                line.setLineWidth(Math.max(0.5f, width));
                line.setAlpha(thickness <= 0 ? 0 : canvas.getAlpha());
            }
        }
        canvas.requestRedraw();
    }

    // ------------------------------------------------------------ settings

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

    private static Color opaque(Color c) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue());
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);

        startButton = new AlcSubButton("Start", null);
        startButton.setIcon(swatch(startColor));
        startButton.setToolTipText("Set the gradient's start to the current colour");
        startButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                startColor = opaque(canvas.getColor());
                startButton.setIcon(swatch(startColor));
            }
        });
        subToolBarSection.add(startButton);

        endButton = new AlcSubButton("End", null);
        endButton.setIcon(swatch(endColor));
        endButton.setToolTipText("Set the gradient's end to the current colour");
        endButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                endColor = opaque(canvas.getColor());
                endButton.setIcon(swatch(endColor));
            }
        });
        subToolBarSection.add(endButton);

        final AlcSubToggleButton rainbowButton = new AlcSubToggleButton("Rainbow", null);
        rainbowButton.setToolTipText("Off: blend straight between the colours. On: travel around the colour wheel");
        rainbowButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                rainbow = rainbowButton.isSelected();
            }
        });
        subToolBarSection.add(rainbowButton);

        final AlcSubToggleButton stepButton = new AlcSubToggleButton("Step", null);
        stepButton.setToolTipText("Off: each stroke takes a random colour from the gradient. On: strokes step along it in order");
        stepButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                step = stepButton.isSelected();
                stepAt = 0;
            }
        });
        subToolBarSection.add(stepButton);

        final AlcSubSlider minSlider = new AlcSubSlider("Min Spin", 0, 360, minSpin);
        final AlcSubSlider maxSlider = new AlcSubSlider("Max Spin", 0, 720, maxSpin);
        minSlider.setToolTipText("The slowest a stroke spins (degrees per second)");
        maxSlider.setToolTipText("The fastest a stroke spins (degrees per second)");
        minSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                minSpin = minSlider.getValue();
                if (maxSpin < minSpin) {
                    maxSpin = minSpin;
                    maxSlider.setValue(minSpin);
                }
            }
        });
        maxSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                maxSpin = maxSlider.getValue();
                if (minSpin > maxSpin) {
                    minSpin = maxSpin;
                    minSlider.setValue(maxSpin);
                }
            }
        });
        subToolBarSection.add(minSlider);
        subToolBarSection.add(maxSlider);

        final AlcSubToggleButton bothButton = new AlcSubToggleButton("Both Ways", null);
        bothButton.setSelected(bothWays);
        bothButton.setToolTipText("On: strokes spin either way at random. Off: all clockwise");
        bothButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                bothWays = bothButton.isSelected();
            }
        });
        subToolBarSection.add(bothButton);

        pivotButton = new AlcSubButton("Set Pivot", null);
        pivotButton.setToolTipText("Then click on the canvas: new strokes spin around that point (until set, the centre)");
        pivotButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                settingPivot = true;
                pivotButton.setText("Click the pivot...");
            }
        });
        subToolBarSection.add(pivotButton);

        final AlcSubToggleButton ownButton = new AlcSubToggleButton("Own Centre", null);
        ownButton.setToolTipText("On: each stroke spins around its own centre instead of the pivot");
        ownButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                ownCentre = ownButton.isSelected();
            }
        });
        subToolBarSection.add(ownButton);

        final AlcSubSlider lightSlider = new AlcSubSlider("Outline Light", 0, 100, lightness);
        lightSlider.setToolTipText("How much brighter the outline is than the stroke (the music adds more)");
        lightSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                lightness = lightSlider.getValue();
            }
        });
        subToolBarSection.add(lightSlider);

        final AlcSubSlider widthSlider = new AlcSubSlider("Outline Width", 0, 20, thickness);
        widthSlider.setToolTipText("The outline's thickness - 0 for none (the music makes it thicker)");
        widthSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                thickness = widthSlider.getValue();
            }
        });
        subToolBarSection.add(widthSlider);

        music.addTo(subToolBarSection);
    }
}
