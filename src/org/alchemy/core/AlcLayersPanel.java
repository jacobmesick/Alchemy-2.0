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
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/** Window for the stroke limit (toolbar > Layers). */
final class AlcLayersPanel extends JDialog {

    private final JLabel count = new JLabel();
    private final JLabel perf = new JLabel();

    AlcLayersPanel(java.awt.Frame owner) {
        super(owner, "Layers - stroke limit", false);
        AlcWindowMemory.remember(this, "layers");
        final AlcLayerLimit lim = AlcLayerLimit.get();

        final JCheckBox on = new JCheckBox("Keep only the newest strokes", lim.isEnabled());
        final JLabel value = new JLabel();
        final JSlider slider = new JSlider(AlcLayerLimit.MIN, AlcLayerLimit.MAX, lim.getLimit());
        slider.setMajorTickSpacing(35);
        slider.setPaintTicks(true);
        value.setText(lim.getLimit() + " strokes");
        slider.setEnabled(lim.isEnabled());
        slider.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                value.setText(slider.getValue() + " strokes");
                if (!slider.getValueIsAdjusting()) {
                    lim.setLimit(slider.getValue());
                }
            }
        });
        on.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                lim.setEnabled(on.isSelected());
                slider.setEnabled(on.isSelected());
            }
        });

        JPanel text = new JPanel();
        text.setLayout(new BoxLayout(text, BoxLayout.PAGE_AXIS));
        text.add(new JLabel("<html>When the canvas holds more strokes than this, the oldest<br>"
                + "(lowest) ones are deleted as you draw - an endless canvas<br>"
                + "for live shows that keeps the computer running smoothly.<br>"
                + "A stroke is everything one pen-down to pen-up made.</html>"));
        text.add(Box.createVerticalStrut(10));
        text.add(on);
        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.add(slider, BorderLayout.CENTER);
        row.add(value, BorderLayout.EAST);
        text.add(row);
        text.add(Box.createVerticalStrut(6));
        text.add(count);

        // Performance
        text.add(Box.createVerticalStrut(12));
        JLabel perfTitle = new JLabel("Performance");
        perfTitle.setFont(perfTitle.getFont().deriveFont(java.awt.Font.BOLD));
        text.add(perfTitle);
        text.add(perf);
        // Kinseam: Performance mode and auto resolution
        text.add(Box.createVerticalStrut(6));
        final javax.swing.JComboBox modeBox = new javax.swing.JComboBox(AlcPerfGuard.MODES);
        modeBox.setSelectedIndex(AlcPerfGuard.get().getMode());
        modeBox.setToolTipText("Laptop: 30 fps, live resolution may drop to 50%. Standard: 60 fps, may drop to 75%. Beast: 60 fps, all but 2 cores, always full resolution.");
        final javax.swing.JComboBox autoBox = new javax.swing.JComboBox(AlcPerfGuard.AUTO);
        autoBox.setSelectedIndex(AlcPerfGuard.get().getAuto());
        autoBox.setToolTipText("When a frame takes too long to draw, draw live frames at a lower resolution\n(the screen and Spout scale them up), and go back up when there is room again.");
        JPanel modeRow = new JPanel(new BorderLayout(8, 0));
        modeRow.add(new JLabel("Mode"), BorderLayout.WEST);
        modeRow.add(modeBox, BorderLayout.CENTER);
        text.add(modeRow);
        text.add(Box.createVerticalStrut(4));
        JPanel autoRow = new JPanel(new BorderLayout(8, 0));
        autoRow.add(new JLabel("Live resolution"), BorderLayout.WEST);
        autoRow.add(autoBox, BorderLayout.CENTER);
        text.add(autoRow);
        text.add(new JLabel("<html><small>If frames get slow, live strokes are drawn at a lower resolution until there<br>"
                + "is room again. Saved pictures and the stroke you are drawing stay sharp.</small></html>"));
        text.add(Box.createVerticalStrut(6));
        final JLabel fpsValue = new JLabel(Alchemy.canvas.getMaxFps() + " fps");
        final JSlider fps = new JSlider(20, 60, Alchemy.canvas.getMaxFps());
        fps.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                fpsValue.setText(fps.getValue() + " fps");
                if (!fps.getValueIsAdjusting()) {
                    Alchemy.canvas.setMaxFps(fps.getValue());
                }
            }
        });
        JPanel fpsRow = new JPanel(new BorderLayout(8, 0));
        fpsRow.add(new JLabel("Live frame rate cap"), BorderLayout.WEST);
        fpsRow.add(fps, BorderLayout.CENTER);
        fpsRow.add(fpsValue, BorderLayout.EAST);
        text.add(fpsRow);
        text.add(new JLabel("<html><small>Lower the cap (e.g. 30) to leave more of the computer for Resolume.</small></html>"));
        // Kinseam: how many CPU cores draw the strokes
        text.add(Box.createVerticalStrut(8));
        final int maxCores = AlcParallel.maxCores();
        final JLabel coresValue = new JLabel(AlcParallel.getCores() + " of " + maxCores);
        final JSlider cores = new JSlider(1, Math.max(2, maxCores), AlcParallel.getCores());
        cores.setEnabled(maxCores > 1);
        cores.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                coresValue.setText(cores.getValue() + " of " + maxCores);
                if (!cores.getValueIsAdjusting()) {
                    AlcParallel.setCores(cores.getValue());
                    Alchemy.canvas.redraw(true);
                }
            }
        });
        modeBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcPerfGuard.get().setMode(modeBox.getSelectedIndex());
                // show what the mode set
                fps.setValue(Alchemy.canvas.getMaxFps());
                cores.setValue(AlcParallel.getCores());
                autoBox.setSelectedIndex(AlcPerfGuard.get().getAuto());
            }
        });
        autoBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcPerfGuard.get().setAuto(autoBox.getSelectedIndex());
            }
        });
        JPanel coresRow = new JPanel(new BorderLayout(8, 0));
        coresRow.add(new JLabel("CPU cores for drawing"), BorderLayout.WEST);
        coresRow.add(cores, BorderLayout.CENTER);
        coresRow.add(coresValue, BorderLayout.EAST);
        text.add(coresRow);
        text.add(new JLabel("<html><small>More cores draw many strokes faster. Leave a few free for Resolume,<br>"
                + "OBS or Blender (default: half of this computer's cores, at most 8).</small></html>"));
        for (java.awt.Component c : text.getComponents()) {
            if (c instanceof javax.swing.JComponent) {
                ((javax.swing.JComponent) c).setAlignmentX(LEFT_ALIGNMENT);
            }
        }

        JButton close = new JButton("Close");
        close.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setVisible(false);
            }
        });
        JPanel buttons = new JPanel();
        buttons.add(close);

        JPanel root = new JPanel(new BorderLayout(0, 8));
        root.setBorder(BorderFactory.createEmptyBorder(12, 12, 8, 12));
        root.add(text, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);
        setContentPane(root);

        new Timer(400, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (isVisible()) {
                    refresh();
                }
            }
        }).start();
        refresh();
        pack();
    }

    private void refresh() {
        count.setText("On the canvas now: " + AlcLayerLimit.get().getStrokeCount() + " strokes");
        float r = AlcPerf.getRendersPerSecond(), ms = AlcPerf.getMsPerRender();
        int shapes = Alchemy.canvas.shapes.size(), cachedN = Math.min(shapes, Alchemy.canvas.getCachedCount());
        String load = ms * r < 250 ? "light" : ms * r < 500 ? "moderate" : "heavy";
        perf.setText(String.format("<html>Live drawing: %.0f frames/s, %.1f ms each (%s load) - %d shapes, %d cached<br>"
                + "%d cores (%d in use), live resolution %d%%</html>",
                r, ms, load, shapes, cachedN, AlcParallel.getCores(), Math.min(AlcParallel.getCores(), AlcParallel.getTunedThreads()),
                Math.round(Alchemy.canvas.getRenderScale() * 100)));
    }

    void open() {
        refresh();
        AlcWindowMemory.place(this, "layers", false);   // Kinseam: where it was last time
        setVisible(true);
    }
}
