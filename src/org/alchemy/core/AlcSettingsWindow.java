/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/** Small settings windows for Auto-draw and Motion (right-click their toolbar buttons). */
final class AlcSettingsWindow extends JDialog {

    private final JPanel grid = new JPanel(new GridBagLayout());
    private int row = 0;

    AlcSettingsWindow(String title, String help) {
        super(Alchemy.window, title, false);
        AlcWindowMemory.remember(this, "settings." + title);
        JPanel root = new JPanel(new BorderLayout(0, 10));
        root.setBorder(BorderFactory.createEmptyBorder(12, 12, 8, 12));
        root.add(new JLabel("<html>" + help + "</html>"), BorderLayout.NORTH);
        root.add(grid, BorderLayout.CENTER);
        JButton close = new JButton("Close");
        close.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setVisible(false);
            }
        });
        JPanel b = new JPanel();
        b.add(close);
        root.add(b, BorderLayout.SOUTH);
        setContentPane(root);
    }

    void slider(String name, String unit, int min, int max, int value, final AlcSubControls.Setter setter) {
        final JLabel v = new JLabel(value + unit);
        final String u = unit;
        final JSlider s = new JSlider(min, max, value);
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                v.setText(s.getValue() + u);
                setter.set(s.getValue());
            }
        });
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row++;
        c.insets = new Insets(2, 0, 2, 8);
        c.anchor = GridBagConstraints.WEST;
        grid.add(new JLabel(name), c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        grid.add(s, c);
        c.gridx = 2;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        grid.add(v, c);
    }

    void check(String name, boolean value, final AlcSubControls.Setter setter) {
        final JCheckBox b = new JCheckBox(name, value);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setter.set(b.isSelected() ? 1 : 0);
            }
        });
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row++;
        c.gridwidth = 3;
        c.anchor = GridBagConstraints.WEST;
        grid.add(b, c);
    }

    void open() {
        pack();
        AlcWindowMemory.place(this, "settings." + getTitle(), false);   // Kinseam: where it was last time
        setVisible(true);
    }

    // ------------------------------------------------------------------

    static AlcSettingsWindow auto() {
        final AlcAutoDraw a = AlcAutoDraw.get();
        AlcSettingsWindow w = new AlcSettingsWindow("Auto-draw",
                "Draws your last stroke again on the beat, through the current brush,<br>"
                + "a little different each time. Draw a new stroke to change what it repeats.");
        w.slider("Every", " kicks", 1, 16, a.every, new AlcSubControls.Setter() {

            public void set(int v) {
                a.every = v;
                a.save();
            }
        });
        w.slider("Jitter", " px", 0, 200, a.jitter, new AlcSubControls.Setter() {

            public void set(int v) {
                a.jitter = v;
                a.save();
            }
        });
        w.slider("Drift", " px", 0, 200, a.drift, new AlcSubControls.Setter() {

            public void set(int v) {
                a.drift = v;
                a.save();
            }
        });
        w.slider("Rotate", "", 0, 100, a.rotate, new AlcSubControls.Setter() {

            public void set(int v) {
                a.rotate = v;
                a.save();
            }
        });
        w.slider("Scale", " %", 0, 80, a.scale, new AlcSubControls.Setter() {

            public void set(int v) {
                a.scale = v;
                a.save();
            }
        });
        w.slider("Speed", " %", 25, 400, a.speed, new AlcSubControls.Setter() {

            public void set(int v) {
                a.speed = v;
                a.save();
            }
        });
        w.check("Evolve - each repeat becomes the next one's starting point", a.evolve, new AlcSubControls.Setter() {

            public void set(int v) {
                a.evolve = v == 1;
                a.save();
            }
        });
        return w;
    }

    static AlcSettingsWindow motion() {
        final AlcMotion m = AlcMotion.get();
        AlcSettingsWindow w = new AlcSettingsWindow("Motion",
                "Everything already drawn slowly turns, zooms and drifts. Older strokes<br>"
                + "have moved further, so zoom in for a tunnel, out for a vortex.<br>"
                + "Strokes a live brush is animating are left alone.");
        w.slider("Spin", "", -100, 100, m.spin, new AlcSubControls.Setter() {

            public void set(int v) {
                m.spin = v;
                m.save();
            }
        });
        w.slider("Zoom", "", -100, 100, m.zoom, new AlcSubControls.Setter() {

            public void set(int v) {
                m.zoom = v;
                m.save();
            }
        });
        w.slider("Drift X", "", -100, 100, m.driftX, new AlcSubControls.Setter() {

            public void set(int v) {
                m.driftX = v;
                m.save();
            }
        });
        w.slider("Drift Y", "", -100, 100, m.driftY, new AlcSubControls.Setter() {

            public void set(int v) {
                m.driftY = v;
                m.save();
            }
        });
        w.slider("Music", "", 0, 100, m.react, new AlcSubControls.Setter() {

            public void set(int v) {
                m.react = v;
                m.save();
            }
        });
        w.slider("Kick push", "", 0, 100, m.kick, new AlcSubControls.Setter() {

            public void set(int v) {
                m.kick = v;
                m.save();
            }
        });
        w.check("Freeze also stops the motion (locks everything in place)", m.freezeStops, new AlcSubControls.Setter() {

            public void set(int v) {
                m.freezeStops = v == 1;
                m.save();
            }
        });
        w.check("Delete strokes that move far off the canvas or shrink to nothing", m.cull, new AlcSubControls.Setter() {

            public void set(int v) {
                m.cull = v == 1;
                m.save();
            }
        });
        return w;
    }
}
