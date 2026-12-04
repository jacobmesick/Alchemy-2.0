/*
 * Flow Field - a module for Alchemy (http://al.chemy.org)
 *
 * Dragging seeds particles that travel along an invisible, slowly
 * drifting noise field, leaving organic hair/smoke/current-like lines.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

public class FlowField extends AlcModule {

    /** Kinseam: Music and React */
    private final AlcMusic music = new AlcMusic(this);

    private int density = 6;      // particles per dab
    private int length = 60;      // steps per particle
    private int scale = 25;       // field zoom (bigger = smoother, larger swirls)
    private int turbulence = 3;   // how many turns the field can make
    private int spread = 20;      // radius particles start within
    private int spacing = 12;     // pixels between dabs
    private boolean drift = true; // field slowly changes while drawing

    private float z = 0;
    private Point2D.Float lastDab;
    private AlcToolBarSubSection subToolBarSection;

    public FlowField() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        z = math.random(1000);
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    private AlcSubSlider slider(String name, String tip, int min, int max, int v, final int which) {
        final AlcSubSlider s = new AlcSubSlider(name, min, max, v);
        s.setToolTipText(tip);
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                int val = s.getValue();
                switch (which) {
                    case 0: density = val; break;
                    case 1: length = val; break;
                    case 2: scale = val; break;
                    case 3: turbulence = val; break;
                    case 4: spread = val; break;
                    case 5: spacing = val; break;
                }
            }
        });
        return s;
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        subToolBarSection.add(slider("Density", "Particles released per dab", 1, 30, density, 0));
        subToolBarSection.add(slider("Length", "How far each particle travels", 5, 300, length, 1));
        subToolBarSection.add(slider("Scale", "Size of the swirls in the field", 1, 100, scale, 2));
        subToolBarSection.add(slider("Turbulence", "How twisty the field is", 1, 10, turbulence, 3));
        subToolBarSection.add(slider("Spread", "Radius particles start within", 0, 150, spread, 4));
        subToolBarSection.add(slider("Spacing", "Distance between dabs while dragging", 1, 80, spacing, 5));

        final AlcSubToggleButton driftButton = new AlcSubToggleButton("Drift", null);
        driftButton.setSelected(drift);
        driftButton.setToolTipText("Let the field slowly change while you draw");
        driftButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                drift = driftButton.isSelected();
            }
        });
        subToolBarSection.add(driftButton);

        AlcSubButton newFieldButton = new AlcSubButton("New Field", null);
        newFieldButton.setToolTipText("Pick a completely different field");
        newFieldButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                z = math.random(1000);
            }
        });
        subToolBarSection.add(newFieldButton);
        music.addTo(subToolBarSection);
    }

    private void dab(Point2D.Float p) {
        float ns = 1f / (scale * 20f);     // noise sampling scale
        float step = 2f;
        float w = canvas.getWidth(), h = canvas.getHeight();

        float sw = music.swell();
        float turb = turbulence * (1f + music.amount() * music.level() * 1.5f);
        int len = Math.round(length * sw);
        for (int i = 0; i < density; i++) {
            double a0 = math.random((float) (Math.PI * 2));
            float r = spread > 0 ? math.random(spread) : 0;
            float x = p.x + (float) Math.cos(a0) * r;
            float y = p.y + (float) Math.sin(a0) * r;

            AlcShape shape = new AlcShape(new Point2D.Float(x, y));
            shape.setStyle(STYLE_STROKE);
            int added = 0;
            for (int s = 0; s < len; s++) {
                float angle = math.noise(x * ns, y * ns, z) * (float) (Math.PI * 2) * turb;
                x += Math.cos(angle) * step;
                y += Math.sin(angle) * step;
                if (x < -50 || y < -50 || x > w + 50 || y > h + 50) {
                    break;
                }
                // Add a point every few steps to keep shapes light
                if (s % 3 == 2) {
                    shape.curveTo(new Point2D.Float(x, y));
                    added++;
                }
            }
            if (added > 1) {
                canvas.createShapes.add(shape);
            }
        }
        if (drift) {
            z += 0.004f;
        }
    }

    @Override
    public void mousePressed(MouseEvent e) {
        lastDab = new Point2D.Float(e.getX(), e.getY());
        dab(lastDab);
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        Point2D.Float p = new Point2D.Float(e.getX(), e.getY());
        if (lastDab == null || p.distance(lastDab) >= spacing) {
            dab(p);
            lastDab = p;
            canvas.redraw();
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        lastDab = null;
        canvas.redraw();
        canvas.commitShapes();
    }
}
