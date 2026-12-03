/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Copyright (c) 2007-2010 Karl D.D. Willis
 *  Kaleidoscope added for Alchemy 2.0 (community edition)
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  Alchemy is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with Alchemy.  If not, see <http://www.gnu.org/licenses/>.
 *
 */
package org.alchemy.affect;

import org.alchemy.core.*;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GradientPaint;
import java.awt.event.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Mirror Module
 * Horizontal and vertical reflections (Karl D.D. Willis), plus a Kaleidoscope
 * mode for Alchemy 2.0: 2 to 12 segments turning around the mirror centre,
 * optionally reflected inside each segment like a real kaleidoscope.
 * Move sets the centre for both.
 * @author Karl D.D. Willis
 */
public class Mirror extends AlcModule implements AlcConstants {

    private AlcToolBarSubSection subToolBarSection;
    private boolean horizontal = true;
    private boolean vertical = false;
    private boolean kaleidoscope = false;
    private int segments = 6;
    private boolean reflect = true;
    private int baseHorizontalAxis, horizontalAxis, baseVerticalAxis, verticalAxis;
    private boolean selectAxis = false;
    private boolean firstSelect = false;
    /** The copies made of every shape, rebuilt when the settings or centre change */
    private List<AffineTransform> transforms = new ArrayList<AffineTransform>();
    private int builtFor = Integer.MIN_VALUE;

    /** Creates a new instance of Mirror */
    public Mirror() {
    }

    @Override
    protected void setup() {
        // Set the initial axis to the middle
        resetAxis();
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
        resetAxis();
        publishLive();
    }

    @Override
    protected void cleared() {
        firstSelect = true;
    }

    public void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);

        // Horizontal button
        AlcSubToggleButton horizontalButton = new AlcSubToggleButton("Horizontal", AlcUtil.getUrlPath("horizontal.png", getClassLoader()));
        horizontalButton.setSelected(true);
        horizontalButton.setToolTipText("Mirror left and right across the centre");
        horizontalButton.addActionListener(
                new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        horizontal = !horizontal;
                        invalidate();
                    }
                });
        subToolBarSection.add(horizontalButton);

        // Vertical button
        AlcSubToggleButton verticalButton = new AlcSubToggleButton("Vertical", AlcUtil.getUrlPath("vertical.png", getClassLoader()));
        verticalButton.setToolTipText("Mirror top and bottom across the centre (with Horizontal: four-way)");
        verticalButton.addActionListener(
                new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        vertical = !vertical;
                        invalidate();
                    }
                });
        subToolBarSection.add(verticalButton);

        // Kaleidoscope (Alchemy 2.0)
        subToolBarSection.add(AlcSubControls.toggle("Kaleidoscope",
                "Repeat around the centre like a kaleidoscope (replaces Horizontal / Vertical)", kaleidoscope,
                new AlcSubControls.Setter() {

                    public void set(int v) {
                        kaleidoscope = v == 1;
                        invalidate();
                    }
                }));
        subToolBarSection.add(AlcSubControls.slider("Segments", "Kaleidoscope: how many times the pattern repeats around the centre",
                2, 12, segments, new AlcSubControls.Setter() {

                    public void set(int v) {
                        segments = v;
                        invalidate();
                    }
                }));
        subToolBarSection.add(AlcSubControls.toggle("Reflect", "Kaleidoscope: mirror inside each segment too (off: just rotate)",
                reflect, new AlcSubControls.Setter() {

                    public void set(int v) {
                        reflect = v == 1;
                        invalidate();
                    }
                }));

        // Move Axis
        AlcSubButton moveAxisButton = new AlcSubButton("Move", AlcUtil.getUrlPath("move.png", getClassLoader()));
        moveAxisButton.setToolTipText("Move the mirror / kaleidoscope centre");
        moveAxisButton.addActionListener(
                new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        selectAxis = true;
                        firstSelect = true;
                        canvas.setCreateEvents(false);
                        canvas.commitShapes();
                    }
                });
        subToolBarSection.add(moveAxisButton);

        // Reset Button
        AlcSubButton resetButton = new AlcSubButton("Reset", AlcUtil.getUrlPath("reset.png", getClassLoader()));
        resetButton.setToolTipText("Put the centre back in the middle of the canvas");
        resetButton.addActionListener(
                new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        resetAxis();
                    }
                });
        subToolBarSection.add(resetButton);
    }

    private void invalidate() {
        builtFor = Integer.MIN_VALUE;
        publishLive();
    }

    /** Share the copies with the canvas so brushes that place shapes directly
     *  (Lightning, Ink Bleed, Stamps...) are mirrored too, at draw time. */
    private void publishLive() {
        horizontalAxis = baseHorizontalAxis;
        verticalAxis = baseVerticalAxis;
        buildTransforms();
        AlcCanvas.liveMirror = transforms.isEmpty() ? null
                : transforms.toArray(new AffineTransform[transforms.size()]);
    }

    @Override
    protected void deselect() {
        AlcCanvas.liveMirror = null;
    }

    /** Rebuild the list of copies if anything changed. */
    private void buildTransforms() {
        int key = (kaleidoscope ? 1 : 0) | (horizontal ? 2 : 0) | (vertical ? 4 : 0) | (reflect ? 8 : 0)
                | (segments << 4) | (horizontalAxis << 9) ^ (verticalAxis << 20);
        if (key == builtFor) {
            return;
        }
        builtFor = key;
        transforms = new ArrayList<AffineTransform>();
        double cx = horizontalAxis, cy = verticalAxis;
        if (kaleidoscope) {
            for (int k = 1; k < segments; k++) {
                transforms.add(AffineTransform.getRotateInstance(Math.PI * 2 * k / segments, cx, cy));
            }
            if (reflect) {
                // mirror across the line through the centre, then turn it into every segment
                AffineTransform flip = new AffineTransform();
                flip.translate(cx, cy);
                flip.scale(1, -1);
                flip.translate(-cx, -cy);
                for (int k = 0; k < segments; k++) {
                    AffineTransform t = AffineTransform.getRotateInstance(Math.PI * 2 * k / segments, cx, cy);
                    t.concatenate(flip);
                    transforms.add(t);
                }
            }
        } else {
            AffineTransform h = new AffineTransform(-1, 0, 0, 1, cx * 2, 0);
            AffineTransform v = new AffineTransform(1, 0, 0, -1, 0, cy * 2);
            if (horizontal) {
                transforms.add(h);
            }
            if (vertical) {
                transforms.add(v);
            }
            if (horizontal && vertical) {
                AffineTransform hv = new AffineTransform(h);
                hv.concatenate(v);
                transforms.add(hv);
            }
        }
    }

    @Override
    protected void affect() {

        //If the canvas is zoomed, calculate the "zoomed" axis location
        if (canvas.isCanvasZoomed()) {
            horizontalAxis = (int) canvas.calculateZoomedX(baseHorizontalAxis);
            verticalAxis = (int) canvas.calculateZoomedY(baseVerticalAxis);
        //Canvas is not zoomed, use the base axis location
        } else {
            horizontalAxis = baseHorizontalAxis;
            verticalAxis = baseVerticalAxis;
        }

        if (selectAxis) {
            return;
        }
        buildTransforms();
        int copies = transforms.size();
        if (copies == 0) {
            return;
        }
        int numOfCreateShapes = canvas.createShapes.size();
        for (int i = 0; i < numOfCreateShapes; i++) {
            AlcShape shape = canvas.createShapes.get(i);
            GeneralPath originalPath = shape.getPath();
            ArrayList<Point2D.Float> spine = shape.getSpine();
            for (int c = 0; c < copies; c++) {
                AffineTransform t = transforms.get(c);
                int index = i * copies + c;
                GeneralPath path = new GeneralPath(originalPath);
                path.transform(t);

                if (canvas.affectShapes.size() == index) {
                    // ADD
                    AlcShape cloneShape;
                    if (shape.hasSpine()) {
                        cloneShape = shape.customClone(transformSpine(spine, t), shape.getSpineWidth());
                    } else {
                        cloneShape = shape.customClone(path);
                    }
                    // the copy keeps the stroke's own colour (brushes like Gradient Trail set their own)
                    cloneShape.setAlpha(shape.getAlpha());
                    cloneShape.setColor(shape.getColor());
                    GradientPaint gp = cloneShape.getGradientPaint();
                    if (gp != null) {
                        cloneShape.setGradientPaint(transformGradient(gp, t));
                    }
                    canvas.affectShapes.add(cloneShape);
                } else if (index < canvas.affectShapes.size()) {
                    // REPLACE
                    AlcShape thisShape = canvas.affectShapes.get(index);
                    thisShape.setPath(path);
                    thisShape.setStyle(shape.getStyle());
                    if (thisShape.getAlpha() != shape.getAlpha()) {
                        thisShape.setAlpha(shape.getAlpha());
                    }
                    if (thisShape.getColor().getRGB() != shape.getColor().getRGB()) {
                        thisShape.setColor(shape.getColor());
                    }
                    if (thisShape.getLineWidth() != shape.getLineWidth()) {
                        thisShape.setLineWidth(shape.getLineWidth());
                    }
                    if (thisShape.hasSpine()) {
                        thisShape.setSpine(transformSpine(spine, t));
                    }
                    // Make sure the points tally is up to date
                    thisShape.setTotalPoints(shape.getTotalPoints());
                }
            }
        }
    }

    private static ArrayList<Point2D.Float> transformSpine(ArrayList<Point2D.Float> spine, AffineTransform t) {
        ArrayList<Point2D.Float> out = new ArrayList<Point2D.Float>(spine.size());
        for (Point2D.Float p : spine) {
            Point2D.Float q = new Point2D.Float();
            t.transform(p, q);
            out.add(q);
        }
        return out;
    }

    private static GradientPaint transformGradient(GradientPaint gp, AffineTransform t) {
        Point2D p1 = t.transform(gp.getPoint1(), null), p2 = t.transform(gp.getPoint2(), null);
        return new GradientPaint((float) p1.getX(), (float) p1.getY(), gp.getColor1(),
                (float) p2.getX(), (float) p2.getY(), gp.getColor2());
    }

    private void resetAxis() {
        Dimension size = canvas.getSize();
        baseHorizontalAxis = size.width / 2;
        baseVerticalAxis = size.height / 2;
        invalidate();
    }

    @Override
    public void mouseMoved(MouseEvent e) {
        if (selectAxis) {

            Dimension size = canvas.getSize();

            GeneralPath line = new GeneralPath(new Line2D.Float(e.getX(), 0, e.getX(), size.height));
            line.append(new Line2D.Float(0, e.getY(), size.width, e.getY()), false);

            if (firstSelect) {
                firstSelect = false;
                canvas.guideShapes.clear();
                AlcShape axis = new AlcShape(line, new Color(0, 255, 255), 100, STYLE_STROKE, 1);
                canvas.guideShapes.add(axis);
            } else {
                if (canvas.getCurrentGuideShape() != null) {
                    canvas.getCurrentGuideShape().setPath(line);
                }
            }
            canvas.redraw();
        }
    }

    @Override
    public void mousePressed(MouseEvent e) {
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (selectAxis) {
            canvas.removeCurrentGuideShape();
            baseHorizontalAxis = e.getX();
            baseVerticalAxis = e.getY();
            selectAxis = false;
            canvas.setCreateEvents(true);
            invalidate();
            canvas.redraw();
        }
    }
}
