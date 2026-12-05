/*
 * Pulse Dots - a module for Alchemy (http://al.chemy.org)
 *
 * Draw a stroke and it becomes a path of dots (or dashes) that march along
 * it to the music. Each dot is its own variation of the stroke colour.
 *   Flow  - dots glide faster the louder the music is
 *   Beat  - dots jump forward on every detected kick/beat
 *   Swell - dots grow with the bass
 * With Trail on, strokes age like Gradient Trail: older strokes step from the
 * Start colour to the End colour, the oldest fade out and are removed.
 *
 * Audio comes from Kinseam's shared engine (toolbar > Audio), where the
 * input, beat sensitivity and other audio settings are set once for all brushes.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.ImageIcon;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

public class PulseDots extends AlcModule implements AlcConstants {

    // ------------------------------------------------------------ Settings
    private int spacing = 18;          // px between dots along the path
    private int dotSize = 8;           // px
    private boolean dashes = false;    // round dots or short dashes
    private int variation = 35;        // 0 subtle .. 100 wild colour variation
    private boolean flow = true;       // speed follows loudness
    private boolean beat = true;       // jump forward on beats
    private int speed = 40;            // flow speed scale
    private int swell = 50;            // dot growth with bass
    private boolean trail = false;     // Gradient Trail style ageing
    private int trailLength = 25;
    private int fadeLength = 5;
    private boolean rainbow = false;
    private boolean pressure = true;   // pen pressure sets the dot size along the stroke
    private Color startColor = new Color(255, 0, 0);
    private Color endColor = new Color(0, 60, 255);

    // ------------------------------------------------------------ Strokes
    private static class Stroke {
        float[] xs, ys, cum;           // resampled path and cumulative length
        float[] ps;                    // pen pressure at each point (1 with a mouse)
        float length;
        float phase = 0;               // how far the dots have travelled
        float age = 0;
        Color base;                    // colour when Trail is off
        int baseAlpha;
        float[] dh, ds, db;            // per-dot colour variation
        AlcShape[] dots;
    }
    private final List<Stroke> strokes = new ArrayList<Stroke>();   // newest first
    private final List<Point2D.Float> drawing = new ArrayList<Point2D.Float>();
    private final List<Float> drawingP = new ArrayList<Float>();

    /** The pen's pressure now, or -1 for a mouse */
    private float penPressure() {
        return canvas.getPenType() == PEN_STYLUS ? Math.max(0f, Math.min(1f, canvas.getPenPressure())) : -1f;
    }
    private AlcShape preview;
    private final Random random = new Random();

    private int lastBeatSeen = 0;

    // ----------------------------------------------------------------- UI
    private AlcToolBarSubSection subToolBarSection;
    private AlcSubButton startButton, endButton;
    private Timer animator;
    private long lastFrame;

    public PulseDots() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        audio.use();   // start the shared audio engine
        // Freeze (Enter / MIDI / toolbar): bake current strokes - they keep their look and stop moving
        org.alchemy.core.AlcLive.get().addListener(new org.alchemy.core.AlcLive.Listener() {

            public void freeze() {
                strokes.clear();
            }
        });
        animator = new AlcClockTimer(33, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                animate();
            }
        });
        lastFrame = System.currentTimeMillis();
        animator.start();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
        // Audio and animation keep running so the dots dance while you use other brushes
    }

    @Override
    protected void cleared() {
        strokes.clear();
    }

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

    private interface IntSetter {

        void set(int v);
    }

    private AlcSubSlider slider(String name, String tip, int min, int max, int v, final IntSetter setter) {
        final AlcSubSlider s = new AlcSubSlider(name, min, max, v);
        s.setToolTipText(tip);
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                setter.set(s.getValue());
            }
        });
        return s;
    }

    private AlcSubToggleButton toggle(String name, String tip, boolean on, final IntSetter setter) {
        final AlcSubToggleButton b = new AlcSubToggleButton(name, null);
        b.setSelected(on);
        b.setToolTipText(tip);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setter.set(b.isSelected() ? 1 : 0);
            }
        });
        return b;
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);

        subToolBarSection.add(toggle("Flow", "Dots glide faster the louder the music", flow, new IntSetter() {

            public void set(int v) {
                flow = v == 1;
            }
        }));
        subToolBarSection.add(toggle("Beat", "Dots jump forward on every beat", beat, new IntSetter() {

            public void set(int v) {
                beat = v == 1;
            }
        }));
        subToolBarSection.add(slider("Speed", "How fast the dots travel", 0, 100, speed, new IntSetter() {

            public void set(int v) {
                speed = v;
            }
        }));
        subToolBarSection.add(slider("Swell", "How much the dots grow with the bass", 0, 100, swell, new IntSetter() {

            public void set(int v) {
                swell = v;
            }
        }));
        subToolBarSection.add(slider("Variation", "Colour variation between dots: subtle to wild", 0, 100, variation, new IntSetter() {

            public void set(int v) {
                variation = v;
            }
        }));
        subToolBarSection.add(slider("Size", "Dot size", 2, 40, dotSize, new IntSetter() {

            public void set(int v) {
                dotSize = v;
            }
        }));
        subToolBarSection.add(toggle("Pressure", "Pen pressure sets the dot size along the stroke: light small, firm big", pressure, new IntSetter() {

            public void set(int v) {
                pressure = v == 1;
            }
        }));
        subToolBarSection.add(slider("Spacing", "Distance between dots (applies to new strokes)", 4, 80, spacing, new IntSetter() {

            public void set(int v) {
                spacing = v;
            }
        }));
        subToolBarSection.add(toggle("Dashes", "Short dashes instead of round dots", dashes, new IntSetter() {

            public void set(int v) {
                dashes = v == 1;
            }
        }));

        subToolBarSection.add(toggle("Trail", "Age strokes along the Start-End gradient and fade the oldest out", trail, new IntSetter() {

            public void set(int v) {
                trail = v == 1;
            }
        }));
        startButton = new AlcSubButton("Start", null);
        startButton.setIcon(swatch(startColor));
        startButton.setToolTipText("Trail: set the newest stroke colour to Alchemy's current colour");
        startButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Color c = canvas.getColor();
                startColor = new Color(c.getRed(), c.getGreen(), c.getBlue());
                startButton.setIcon(swatch(startColor));
            }
        });
        subToolBarSection.add(startButton);
        endButton = new AlcSubButton("End", null);
        endButton.setIcon(swatch(endColor));
        endButton.setToolTipText("Trail: set the oldest stroke colour to Alchemy's current colour");
        endButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Color c = canvas.getColor();
                endColor = new Color(c.getRed(), c.getGreen(), c.getBlue());
                endButton.setIcon(swatch(endColor));
            }
        });
        subToolBarSection.add(endButton);
        subToolBarSection.add(toggle("Rainbow", "Trail travels around the colour wheel instead of blending straight", rainbow, new IntSetter() {

            public void set(int v) {
                rainbow = v == 1;
            }
        }));
        subToolBarSection.add(slider("Trail", "Strokes kept in the trail", 3, 60, trailLength, new IntSetter() {

            public void set(int v) {
                trailLength = v;
            }
        }));
        subToolBarSection.add(slider("Fade", "How many of the oldest strokes fade out", 0, 30, fadeLength, new IntSetter() {

            public void set(int v) {
                fadeLength = v;
            }
        }));
    }

    // ------------------------------------------------------------ Drawing

    @Override
    public void mousePressed(MouseEvent e) {
        drawing.clear();
        drawingP.clear();
        drawing.add(new Point2D.Float(e.getX(), e.getY()));
        drawingP.add(penPressure());
        preview = new AlcShape(new Point2D.Float(e.getX(), e.getY()));
        preview.setStyle(STYLE_STROKE);
        preview.setLineWidth(1);
        preview.setAlpha(90);
        canvas.guideShapes.add(preview);
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        Point2D.Float p = new Point2D.Float(e.getX(), e.getY());
        Point2D.Float last = drawing.get(drawing.size() - 1);
        if (p.distance(last) >= 2) {
            drawing.add(p);
            drawingP.add(penPressure());
            if (preview != null) {
                preview.curveTo(p);
            }
            canvas.redraw();
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (preview != null) {
            canvas.guideShapes.remove(preview);
            preview = null;
        }
        Stroke s = buildStroke();
        drawing.clear();
        if (s == null) {
            canvas.redraw();
            return;
        }
        for (Stroke old : strokes) {
            old.age += 1;
        }
        strokes.add(0, s);
        for (AlcShape d : s.dots) {
            canvas.shapes.add(d);
        }
        updateStroke(s, 0, 0);
        canvas.requestRedraw();
    }

    private Stroke buildStroke() {
        int n = drawing.size();
        if (n < 2) {
            return null;
        }
        Stroke s = new Stroke();
        s.xs = new float[n];
        s.ys = new float[n];
        s.cum = new float[n];
        s.ps = new float[n];
        for (int i = 0; i < n; i++) {
            float pr = i < drawingP.size() ? drawingP.get(i) : -1f;
            s.ps[i] = pr < 0 ? 1f : pr;   // a mouse draws at full size
            s.xs[i] = drawing.get(i).x;
            s.ys[i] = drawing.get(i).y;
            s.cum[i] = i == 0 ? 0 : s.cum[i - 1] + (float) drawing.get(i).distance(drawing.get(i - 1));
        }
        s.length = s.cum[n - 1];
        if (s.length < spacing) {
            return null;
        }
        Color c = canvas.getColor();
        s.base = new Color(c.getRed(), c.getGreen(), c.getBlue());
        int count = Math.max(1, (int) (s.length / spacing));
        s.dh = new float[count];
        s.ds = new float[count];
        s.db = new float[count];
        s.dots = new AlcShape[count];
        for (int i = 0; i < count; i++) {
            // Fixed per-dot random offsets, scaled by Variation when drawn
            s.dh[i] = random.nextFloat() * 2 - 1;
            s.ds[i] = random.nextFloat() * 2 - 1;
            s.db[i] = random.nextFloat() * 2 - 1;
            AlcShape d = new AlcShape(new GeneralPath());
            d.setStyle(STYLE_FILL);
            s.dots[i] = d;
        }
        // Alchemy's current opacity setting, as applied to new shapes
        s.baseAlpha = s.dots[0].getAlpha();
        return s;
    }

    // ---------------------------------------------------------- Animation

    private void animate() {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;

        if (strokes.isEmpty()) {
            return;
        }
        // Distance travelled this frame
        float move = 0;
        if (flow) {
            move += dt * speed * 4f * audio.getLevel();
        }
        int beatNow = audio.getBeatCount();
        int beats = Math.min(4, beatNow - lastBeatSeen);
        lastBeatSeen = beatNow;
        if (beat && beats > 0) {
            move += beats * spacing * (0.5f + speed / 100f);
        }
        float grow = 1f + (swell / 100f) * 1.5f * audio.getBass();

        // Drop strokes that undo/clear removed from the canvas
        IdentityHashMap<AlcShape, Boolean> onCanvas = AlcStrokeRecorder.onCanvas();
        List<AlcShape> remove = new ArrayList<AlcShape>();
        Iterator<Stroke> it = strokes.iterator();
        while (it.hasNext()) {
            Stroke s = it.next();
            boolean complete = true;
            for (AlcShape d : s.dots) {
                if (!onCanvas.containsKey(d)) {
                    complete = false;
                    break;
                }
            }
            if (!complete || (trail && s.age >= trailLength)) {
                for (AlcShape d : s.dots) {
                    remove.add(d);
                }
                it.remove();
                continue;
            }
            updateStroke(s, move, grow);
        }
        if (!remove.isEmpty()) {
            IdentityHashMap<AlcShape, Boolean> gone = new IdentityHashMap<AlcShape, Boolean>();
            for (AlcShape d : remove) {
                gone.put(d, Boolean.TRUE);
            }
            Iterator<AlcShape> si = canvas.shapes.iterator();
            while (si.hasNext()) {
                if (gone.containsKey(si.next())) {
                    si.remove();
                }
            }
        }
        canvas.requestRedraw();
    }

    /** Dot size at a point of the stroke: light pressure small, firm pressure big */
    private float size(Stroke s, int k, float f, float base) {
        if (!pressure || s.ps == null) {
            return base;
        }
        float p = s.ps[k] + (s.ps[Math.min(k + 1, s.ps.length - 1)] - s.ps[k]) * f;
        return base * (0.3f + 1.4f * p);
    }

    /** Position, size and colour every dot of a stroke. */
    private void updateStroke(Stroke s, float move, float grow) {
        s.phase = (s.phase + move) % s.length;
        int count = s.dots.length;
        float gap = s.length / count;

        Color base = s.base;
        float fade = 1f;
        if (trail) {
            float t = trailLength > 1 ? Math.min(1f, s.age / (trailLength - 1)) : 1f;
            base = blend(t);
            fade = fadeLength > 0 ? Math.max(0f, Math.min(1f, (trailLength - s.age) / fadeLength)) : 1f;
        }
        float[] hsb = Color.RGBtoHSB(base.getRed(), base.getGreen(), base.getBlue(), null);
        float v = variation / 100f;
        int alpha = Math.round(s.baseAlpha * fade);
        float baseSize = dotSize * (grow <= 0 ? 1f : grow);

        for (int i = 0; i < count; i++) {
            float dist = (i * gap + s.phase) % s.length;
            int k = locate(s.cum, dist);
            float seg = s.cum[k + 1] - s.cum[k];
            float f = seg > 0 ? (dist - s.cum[k]) / seg : 0;
            float x = s.xs[k] + (s.xs[k + 1] - s.xs[k]) * f;
            float y = s.ys[k] + (s.ys[k + 1] - s.ys[k]) * f;
            double angle = Math.atan2(s.ys[k + 1] - s.ys[k], s.xs[k + 1] - s.xs[k]);
            float size = this.size(s, k, f, baseSize);

            GeneralPath path;
            if (dashes) {
                float len = size * 2.2f, w = Math.max(2f, size * 0.6f);
                RoundRectangle2D.Float r = new RoundRectangle2D.Float(-len / 2, -w / 2, len, w, w, w);
                AffineTransform at = new AffineTransform();
                at.translate(x, y);
                at.rotate(angle);
                path = new GeneralPath(at.createTransformedShape(r));
            } else {
                path = new GeneralPath(new Ellipse2D.Float(x - size / 2, y - size / 2, size, size));
            }
            AlcShape d = s.dots[i];
            d.setPath(path);

            // Subtle: shades (brightness/saturation). Wild: neighbouring hues too.
            float h = hsb[0] + s.dh[i] * 0.12f * v * v;
            float sat = clamp(hsb[1] + s.ds[i] * 0.45f * v);
            float bri = clamp(hsb[2] + s.db[i] * 0.45f * v);
            d.setAlpha(alpha);
            d.setColor(Color.getHSBColor(h - (float) Math.floor(h), sat, bri));
        }
    }

    private static int locate(float[] cum, float dist) {
        int lo = 0, hi = cum.length - 2;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (cum[mid] <= dist) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo;
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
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
        float hb = b[0] < a[0] ? b[0] + 1f : b[0];
        float h = a[0] + (hb - a[0]) * t;
        return Color.getHSBColor(h - (float) Math.floor(h),
                a[1] + (b[1] - a[1]) * t,
                a[2] + (b[2] - a[2]) * t);
    }
}
