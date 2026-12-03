/*
 * Circuit Trace - a module for Alchemy (http://al.chemy.org)
 *
 * Draw loosely and the brush lays down straight runs: horizontal, vertical and
 * 45 degrees, turning crisp corners where your hand changes direction - the look
 * of circuit boards and subway maps. Pen pressure (or mouse speed) sets the
 * thickness of each run, a hard press at a corner drops a pad, and Lines draws
 * parallel "bus" traces that turn together.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

public class CircuitTrace extends AlcModule implements AlcConstants {

    // ---- Settings
    private int width = 8;            // base thickness
    private int snap = 24;            // how far you stray before it turns
    private int corner = CircuitGeometry.CORNER_CUT;
    private int pad = CircuitGeometry.PAD_DOT;
    private int lines = 1;            // parallel traces
    private int gap = 10;             // space between parallel traces
    private int grid = 0;             // 0 = off
    private boolean spectrum = false; // parallel lines in shifting colours (subway style)
    private boolean pressurePads = true;

    // ---- State
    private final CircuitGeometry geo = new CircuitGeometry();
    private final List<AlcShape> current = new ArrayList<AlcShape>();
    private Point lastPoint;
    private long lastTime;
    private float smoothSpeed = 0;
    private AlcToolBarSubSection subToolBarSection;

    public CircuitTrace() {
    }

    @Override
    protected void setup() {
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    // ---------------------------------------------------------------- UI

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);

        final AlcSubSlider widthSlider = new AlcSubSlider("Width", 1, 60, width);
        widthSlider.setToolTipText("Trace thickness (pen pressure or mouse speed varies it)");
        widthSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                width = widthSlider.getValue();
            }
        });
        subToolBarSection.add(widthSlider);

        final AlcSubSlider snapSlider = new AlcSubSlider("Snap", 4, 120, snap);
        snapSlider.setToolTipText("How far your hand must stray before the trace turns a corner: low = many short runs, high = long clean runs");
        snapSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                snap = snapSlider.getValue();
            }
        });
        subToolBarSection.add(snapSlider);

        final AlcSubComboBox cornerBox = new AlcSubComboBox("Corners");
        cornerBox.addItem("Cut 45");
        cornerBox.addItem("Sharp");
        cornerBox.addItem("Round");
        cornerBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                int i = cornerBox.getSelectedIndex();
                corner = i == 0 ? CircuitGeometry.CORNER_CUT : i == 1 ? CircuitGeometry.CORNER_SHARP : CircuitGeometry.CORNER_ROUND;
            }
        });
        subToolBarSection.add(cornerBox);

        final AlcSubComboBox padBox = new AlcSubComboBox("Ends");
        padBox.addItem("Dot");
        padBox.addItem("Square");
        padBox.addItem("Ring");
        padBox.addItem("Plain");
        padBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                int i = padBox.getSelectedIndex();
                pad = i == 0 ? CircuitGeometry.PAD_DOT : i == 1 ? CircuitGeometry.PAD_SQUARE
                        : i == 2 ? CircuitGeometry.PAD_RING : CircuitGeometry.PAD_NONE;
            }
        });
        subToolBarSection.add(padBox);

        final AlcSubToggleButton pressButton = new AlcSubToggleButton("Press Pads", null);
        pressButton.setSelected(pressurePads);
        pressButton.setToolTipText("Press hard as the trace turns to leave a pad on that corner (pen tablets)");
        pressButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                pressurePads = pressButton.isSelected();
            }
        });
        subToolBarSection.add(pressButton);

        final AlcSubSlider linesSlider = new AlcSubSlider("Lines", 1, 8, lines);
        linesSlider.setToolTipText("Parallel traces that turn together, like a bus on a circuit board or subway lines");
        linesSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                lines = linesSlider.getValue();
            }
        });
        subToolBarSection.add(linesSlider);

        final AlcSubSlider gapSlider = new AlcSubSlider("Gap", 0, 60, gap);
        gapSlider.setToolTipText("Space between parallel traces");
        gapSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                gap = gapSlider.getValue();
            }
        });
        subToolBarSection.add(gapSlider);

        final AlcSubToggleButton spectrumButton = new AlcSubToggleButton("Spectrum", null);
        spectrumButton.setToolTipText("Give each parallel line its own colour, stepping around the colour wheel");
        spectrumButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                spectrum = spectrumButton.isSelected();
            }
        });
        subToolBarSection.add(spectrumButton);

        final AlcSubSlider gridSlider = new AlcSubSlider("Grid", 0, 80, grid);
        gridSlider.setToolTipText("Lock corners to an invisible grid so separate traces line up (0 = off)");
        gridSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                grid = gridSlider.getValue();
            }
        });
        subToolBarSection.add(gridSlider);
    }

    // ----------------------------------------------------------- Drawing

    private boolean usingPen() {
        return canvas.getPenType() == PEN_STYLUS && canvas.getPenPressure() > 0.0001f;
    }

    /** 0..1 "pressure": the pen's, or for a mouse, slower = heavier (like ink) */
    private float pressure(Point p) {
        if (usingPen()) {
            return Math.min(1f, canvas.getPenPressure());
        }
        long now = System.currentTimeMillis();
        if (lastPoint != null) {
            float dt = Math.max(1, now - lastTime);
            float speed = (float) p.distance(lastPoint) / dt;   // px per ms
            smoothSpeed = smoothSpeed * 0.8f + speed * 0.2f;
        }
        lastPoint = p;
        lastTime = now;
        return Math.max(0f, Math.min(1f, 1f - smoothSpeed / 3f));
    }

    private double widthFor(float pr) {
        return Math.max(1, width * (0.35 + 0.9 * pr));
    }

    @Override
    public void mousePressed(MouseEvent e) {
        Point p = e.getPoint();
        lastPoint = null;
        smoothSpeed = 0;
        geo.snap = snap;
        geo.minRun = Math.max(6, snap * 0.6);
        geo.grid = grid;
        geo.start(p.x, p.y, widthFor(usingPen() ? canvas.getPenPressure() : 0.6f));
        lastPoint = p;
        lastTime = System.currentTimeMillis();
        current.clear();
        Color base = canvas.getColor();
        float[] hsb = Color.RGBtoHSB(base.getRed(), base.getGreen(), base.getBlue(), null);
        for (int i = 0; i < lines; i++) {
            Color c = base;
            if (spectrum && lines > 1) {
                float h = hsb[0] + i / (float) lines;
                c = Color.getHSBColor(h - (float) Math.floor(h), Math.max(0.6f, hsb[1]), Math.max(0.7f, hsb[2]));
            }
            AlcShape s = new AlcShape(new GeneralPath(), c, canvas.getAlpha(), STYLE_FILL, 1);
            current.add(s);
            canvas.createShapes.add(s);
        }
        rebuild();
        canvas.redraw();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (current.isEmpty()) {
            return;
        }
        Point p = e.getPoint();
        float pr = pressure(p);
        geo.add(p.x, p.y, widthFor(pr), pressurePads && usingPen() && pr > 0.75f);
        rebuild();
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (current.isEmpty()) {
            return;
        }
        rebuild();
        current.clear();
        canvas.commitShapes();
        canvas.redraw();
    }

    /** Rebuild every parallel trace from the snapped path */
    private void rebuild() {
        List<Point2D.Double> pts = geo.polyline();
        int runs = Math.max(1, pts.size() - 1);
        double[] w = new double[runs];
        for (int i = 0; i < runs; i++) {
            w[i] = geo.widthOf(i);
        }
        boolean[] hard = new boolean[pts.size()];
        for (int i = 0; i < pts.size() && i < geo.pressed.size(); i++) {
            hard[i] = geo.pressed.get(i);
        }
        double maxW = 0;
        for (double v : w) {
            maxW = Math.max(maxW, v);
        }
        double spacing = maxW + gap;
        for (int i = 0; i < current.size(); i++) {
            double off = (i - (current.size() - 1) / 2.0) * spacing;
            List<Point2D.Double> line = CircuitGeometry.offset(pts, off);
            GeneralPath gp = CircuitGeometry.outline(line, w, hard, corner, pad, 2.2);
            current.get(i).setPath(gp);
        }
    }
}
