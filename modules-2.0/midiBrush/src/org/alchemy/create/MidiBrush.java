/*
 * MIDI Brush - a module for Alchemy (http://al.chemy.org)
 *
 * Draw with live MIDI control: faders and knobs change the brush size,
 * jitter, hue, opacity and radial symmetry while you draw.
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
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;
import javax.sound.midi.MidiDevice;
import javax.sound.midi.MidiMessage;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Receiver;
import javax.sound.midi.ShortMessage;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.alchemy.core.*;

public class MidiBrush extends AlcModule {

    // Parameter indexes
    private static final int SIZE = 0, JITTER = 1, HUE = 2, OPACITY = 3, SYMMETRY = 4;
    private static final String[] NAMES = {"Size", "Jitter", "Hue", "Opacity", "Symmetry"};
    private static final int[] MIN = {1, 0, 0, 5, 1};
    private static final int[] MAX = {60, 50, 100, 100, 16};
    // Default CCs: AKAI MIDI Mix faders 1-5 (factory mapping)
    private static final int[] DEFAULT_CC = {19, 23, 27, 31, 49};

    private final int[] value = {3, 0, 0, 100, 1};
    private final int[] cc = new int[NAMES.length];
    private final AlcSubSlider[] sliders = new AlcSubSlider[NAMES.length];

    private AlcToolBarSubSection subToolBarSection;
    private AlcSubLabel statusLabel;
    private final List<MidiDevice> openDevices = new ArrayList<MidiDevice>();
    private volatile int learnIndex = -1;
    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/midiBrush");

    // Stroke state
    private final List<AlcShape> segment = new ArrayList<AlcShape>();
    private int[] segmentParams = null;
    private Point2D.Float lastPoint;

    public MidiBrush() {
    }

    @Override
    protected void setup() {
        for (int i = 0; i < NAMES.length; i++) {
            cc[i] = prefs.getInt("cc" + i, DEFAULT_CC[i]);
        }
        createSubToolBarSection();
        toolBar.addSubToolBarSection(subToolBarSection);
        openMidi();
    }

    @Override
    protected void reselect() {
        toolBar.addSubToolBarSection(subToolBarSection);
        openMidi();
    }

    @Override
    protected void deselect() {
        // Release the devices so other apps (Resolume, Blender) can use them
        closeMidi();
    }

    private void createSubToolBarSection() {
        subToolBarSection = new AlcToolBarSubSection(this);
        for (int i = 0; i < NAMES.length; i++) {
            final int index = i;
            final AlcSubSlider slider = new AlcSubSlider(NAMES[i], MIN[i], MAX[i], value[i]);
            slider.setToolTipText(NAMES[i] + " (MIDI CC " + cc[i] + ")");
            slider.addChangeListener(new ChangeListener() {

                public void stateChanged(ChangeEvent e) {
                    value[index] = slider.getValue();
                }
            });
            sliders[i] = slider;
            subToolBarSection.add(slider);
        }

        AlcSubButton learnButton = new AlcSubButton("Learn", null);
        learnButton.setToolTipText("Click, then move a knob or fader to assign it. Click again for the next control.");
        learnButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                learnIndex = (learnIndex + 1 >= NAMES.length) ? -1 : learnIndex + 1;
                updateStatus();
            }
        });
        subToolBarSection.add(learnButton);

        AlcSubButton rescanButton = new AlcSubButton("Rescan", null);
        rescanButton.setToolTipText("Look for MIDI controllers again");
        rescanButton.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                closeMidi();
                openMidi();
            }
        });
        subToolBarSection.add(rescanButton);

        statusLabel = new AlcSubLabel("MIDI: -");
        subToolBarSection.add(statusLabel);
    }

    // ---------------------------------------------------------------- MIDI

    private void openMidi() {
        if (!openDevices.isEmpty()) {
            return;
        }
        MidiDevice.Info[] infos = MidiSystem.getMidiDeviceInfo();
        for (MidiDevice.Info info : infos) {
            try {
                MidiDevice device = MidiSystem.getMidiDevice(info);
                // Inputs have transmitters; skip the Java synth/sequencer
                if (device.getMaxTransmitters() == 0
                        || device instanceof javax.sound.midi.Sequencer
                        || device instanceof javax.sound.midi.Synthesizer) {
                    continue;
                }
                device.open();
                device.getTransmitter().setReceiver(new CcReceiver());
                openDevices.add(device);
            } catch (Exception ex) {
                // Device busy or unavailable - skip it
            }
        }
        updateStatus();
    }

    private void closeMidi() {
        for (MidiDevice d : openDevices) {
            try {
                d.close();
            } catch (Exception ex) {
            }
        }
        openDevices.clear();
        updateStatus();
    }

    private void updateStatus() {
        if (statusLabel == null) {
            return;
        }
        final String text;
        if (learnIndex >= 0) {
            text = "Move a control for " + NAMES[learnIndex] + "...";
        } else if (openDevices.isEmpty()) {
            text = "MIDI: none found";
        } else {
            String n = openDevices.get(0).getDeviceInfo().getName();
            text = "MIDI: " + n + (openDevices.size() > 1 ? " +" + (openDevices.size() - 1) : "");
        }
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                statusLabel.setText(text);
            }
        });
    }

    private class CcReceiver implements Receiver {

        public void send(MidiMessage message, long timeStamp) {
            if (!(message instanceof ShortMessage)) {
                return;
            }
            ShortMessage sm = (ShortMessage) message;
            if (sm.getCommand() != ShortMessage.CONTROL_CHANGE) {
                return;
            }
            int number = sm.getData1();
            int data = sm.getData2();

            if (learnIndex >= 0) {
                int i = learnIndex;
                cc[i] = number;
                prefs.putInt("cc" + i, number);
                final AlcSubSlider s = sliders[i];
                final String tip = NAMES[i] + " (MIDI CC " + number + ")";
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        s.setToolTipText(tip);
                    }
                });
                learnIndex = (i + 1 >= NAMES.length) ? -1 : i + 1;
                updateStatus();
                return;
            }

            for (int i = 0; i < NAMES.length; i++) {
                if (cc[i] == number) {
                    final int v = MIN[i] + Math.round((MAX[i] - MIN[i]) * (data / 127f));
                    value[i] = v;
                    final AlcSubSlider s = sliders[i];
                    SwingUtilities.invokeLater(new Runnable() {

                        public void run() {
                            s.setValue(v);
                        }
                    });
                }
            }
        }

        public void close() {
        }
    }

    // ------------------------------------------------------------- Drawing

    private Color strokeColor() {
        Color base = canvas.getColor();
        float[] hsb = Color.RGBtoHSB(base.getRed(), base.getGreen(), base.getBlue(), null);
        float h = (hsb[0] + value[HUE] / 100f) % 1f;
        return Color.getHSBColor(h, hsb[1], hsb[2]);
    }

    private Point2D.Float rotate(Point2D.Float p, int copy, int copies) {
        if (copies <= 1) {
            return new Point2D.Float(p.x, p.y);
        }
        double cx = canvas.getWidth() / 2.0, cy = canvas.getHeight() / 2.0;
        double a = (Math.PI * 2 / copies) * copy;
        double dx = p.x - cx, dy = p.y - cy;
        return new Point2D.Float(
                (float) (cx + dx * Math.cos(a) - dy * Math.sin(a)),
                (float) (cy + dx * Math.sin(a) + dy * Math.cos(a)));
    }

    /** Start a new set of symmetric shapes at p using the current parameters */
    private void startSegment(Point2D.Float p) {
        segment.clear();
        segmentParams = value.clone();
        int copies = value[SYMMETRY];
        Color c = strokeColor();
        int alpha = Math.round(value[OPACITY] * 2.55f);
        for (int k = 0; k < copies; k++) {
            AlcShape shape = new AlcShape(rotate(p, k, copies));
            shape.setLineWidth(value[SIZE]);
            shape.setColor(c);
            shape.setAlpha(alpha);
            canvas.createShapes.add(shape);
            segment.add(shape);
        }
    }

    private boolean paramsChanged() {
        if (segmentParams == null) {
            return true;
        }
        return Math.abs(segmentParams[SIZE] - value[SIZE]) >= 1
                || Math.abs(segmentParams[HUE] - value[HUE]) >= 2
                || Math.abs(segmentParams[OPACITY] - value[OPACITY]) >= 3
                || segmentParams[SYMMETRY] != value[SYMMETRY];
    }

    @Override
    public void mousePressed(MouseEvent e) {
        lastPoint = new Point2D.Float(e.getX(), e.getY());
        startSegment(lastPoint);
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        float j = value[JITTER];
        Point2D.Float p = new Point2D.Float(
                e.getX() + (j > 0 ? math.random(-j, j) : 0),
                e.getY() + (j > 0 ? math.random(-j, j) : 0));

        if (paramsChanged()) {
            // A knob moved mid-stroke: continue from the last point with new settings
            startSegment(lastPoint);
        }
        int copies = segment.size();
        for (int k = 0; k < copies; k++) {
            segment.get(k).curveTo(rotate(p, k, copies));
        }
        lastPoint = p;
        canvas.redraw();
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        segment.clear();
        segmentParams = null;
        canvas.redraw();
        canvas.commitShapes();
    }
}
