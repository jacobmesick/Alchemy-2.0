/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 * 
 *  Copyright (c) 2007-2010 Karl D.D. Willis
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
package org.alchemy.create;

import org.alchemy.core.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/**
 * MicShapes.java
 * @author  Karl D.D. Willis
 */
public class MicShapes extends AlcModule implements AlcConstants {

    /** Kinseam: the shared Audio input (the same capture every brush listens to) */
    private float[] wave;
    private Point2D.Float lastPt;
    private float volume;
    private AlcToolBarSubSection subToolBarSection;
    private boolean shake = false;

    /** Creates a new instance of MicShapes */
    public MicShapes() {
    }

    @Override
    protected void setup() {
        audio.use();
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    @Override
    protected void deselect() {
    }

    @Override
    protected void reselect() {
        audio.use();
        toolBar.addSubToolBarSection(subToolBarSection);
    }

    @Override
    protected void cleared() {
        lastPt = null;
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);

        // Draw mode button
        AlcSubToggleButton drawModeButton = new AlcSubToggleButton("Draw Mode", AlcUtil.getUrlPath("drawmode.png", getClassLoader()));
        drawModeButton.setToolTipText("Change the draw mode between fatten and shake style");

        drawModeButton.addActionListener(
                new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        shake = !shake;
                    }
                });
        subToolBarSection.add(drawModeButton);


        // Volume Slider
        int initialSliderValue = 50;
        final float levelOffset = 0.02F;
        volume = initialSliderValue * levelOffset;
        final AlcSubSlider volumeSlider = new AlcSubSlider("Volume", 0, 100, initialSliderValue);
        volumeSlider.setToolTipText("How strongly the sound shapes the line (the input itself is set in Audio)");
        volumeSlider.addChangeListener(
                new ChangeListener() {

                    public void stateChanged(ChangeEvent e) {
                        if (!volumeSlider.getValueIsAdjusting()) {
                            int value = volumeSlider.getValue();
                            volume = value * levelOffset;
                        //System.out.println(volume);
                        }
                    }
                });
        subToolBarSection.add(volumeSlider);

        // Kinseam: Smooth and Punch
        final AlcSubSlider smoothSlider = new AlcSubSlider("Smooth", 0, 100, smooth);
        smoothSlider.setToolTipText("How smoothly the line follows the sound: 0 = every jitter, 100 = slow, flowing changes");
        smoothSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                smooth = smoothSlider.getValue();
            }
        });
        subToolBarSection.add(smoothSlider);

        final AlcSubSlider punchSlider = new AlcSubSlider("Punch", 0, 100, punch);
        punchSlider.setToolTipText("How hard each kick hits the line: a sudden fat bulge (or kick sideways in shake mode)");
        punchSlider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                punch = punchSlider.getValue();
            }
        });
        subToolBarSection.add(punchSlider);
    }

    /** Kinseam: 0..100, how smoothly the line follows the sound */
    private int smooth = 30;
    /** Kinseam: 0..100, how hard kicks hit the line */
    private int punch = 40;
    private float smoothLevel, smoothShake;
    private int side = 1, lastKick;

    /** A flash on each kick, 1 falling to 0 in about a third of a second */
    private float kickPulse() {
        long ms = audio.msSinceBeat();
        return ms > 1000 ? 0f : (float) Math.exp(-ms / 110.0);
    }

    /** The loudness smoothed by Smooth, plus Punch on the kicks, as a width in px */
    private float level() {
        float raw = audio.getLevel() * 40;
        float k = 1f - smooth / 105f;
        smoothLevel += (raw - smoothLevel) * k;
        return smoothLevel + punch / 100f * 60f * kickPulse();
    }

    @Override
    public void mousePressed(MouseEvent e) {
        AlcShape shape = null;
        Point2D.Float p = canvas.getPenLocation();
        if (shake) {
            shape = new AlcShape(p);
        } else {
            shape = new AlcShape();
            shape.spineTo(p, getMicLevel());
        }
        canvas.createShapes.add(shape);
        lastPt = new Point2D.Float(p.x, p.y);
    }

    @Override
    public void mouseDragged(MouseEvent e) {

        AlcShape currentShape = canvas.getCurrentCreateShape();
        // Need to test if it is null incase the shape has been auto-cleared
        if (currentShape != null) {

            Point2D.Float p = canvas.getPenLocation();
            float micLevel = getMicLevel();
            
            // SHAKE MODE
            if (shake) {
                // the newest sample of the waveform pushes the line sideways
                wave = audio.getWaveform(wave);
                float sample = wave.length > 0 ? wave[wave.length - 1] : 0;
                float raw = sample * 30 * (0.3f + audio.getLevel());
                smoothShake += (raw - smoothShake) * (1f - smooth / 105f);
                int k = audio.getKickCount();
                if (k != lastKick) {
                    lastKick = k;
                    side = -side;   // each kick throws the line to the other side
                }
                double thisLevel = smoothShake + micLevel * 0.2 + side * punch / 100f * 40f * kickPulse();

                Point2D.Float pt = AlcShape.rightAngle(p, lastPt, thisLevel * volume);
                currentShape.curveTo(pt);

            // FATTEN MODE
            } else {
                micLevel = micLevel * volume;
                // Set the min level to 1
                if (micLevel < 1) {
                    micLevel = 1;
                }
                currentShape.spineTo(p, micLevel);
            }
            canvas.redraw();
            lastPt = new Point2D.Float(p.x, p.y);
        }

    }

    @Override
    public void mouseReleased(MouseEvent e) {

        AlcShape currentShape = canvas.getCurrentCreateShape();
        // Need to test if it is null incase the shape has been auto-cleared
        if (currentShape != null) {
            Point2D.Float p = canvas.getPenLocation();
            if (shake) {
                currentShape.lineTo(p);
            }
            canvas.redraw();
            canvas.commitShapes();
        }
    }

    /** Loudness of the shared Audio input as a line width (about 0-40 px at full volume) */
    private float getMicLevel() {
        return level();
    }
}
