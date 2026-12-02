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
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/** Settings and live meters for the shared audio engine (Alchemy Plus). */
class AlcAudioPanel extends JDialog {

    private final AlcAudio audio = AlcAudio.get();
    private final Meter meter = new Meter();
    private final JLabel status = new JLabel(" ");
    private final JComboBox inputBox = new JComboBox();
    private final Timer refresh;
    private int lastBeat;
    private long flashUntil;

    AlcAudioPanel(java.awt.Frame owner) {
        super(owner, "Audio", false);
        setResizable(false);

        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 3, 3, 3);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        int row = 0;

        // Input
        c.gridx = 0;
        c.gridy = row;
        p.add(new JLabel("Input"), c);
        c.gridx = 1;
        c.weightx = 1;
        p.add(inputBox, c);
        c.weightx = 0;
        row++;
        inputBox.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Object sel = inputBox.getSelectedItem();
                if (sel != null && !sel.equals(audio.getInputName())) {
                    audio.setInputName(sel.toString());
                }
            }
        });

        // Meters
        c.gridx = 0;
        c.gridy = row++;
        c.gridwidth = 2;
        p.add(meter, c);
        c.gridy = row++;
        status.setFont(status.getFont().deriveFont(Font.PLAIN, 11f));
        p.add(status, c);
        c.gridwidth = 1;

        row = addSlider(p, c, row, "Beat sensitivity", "Higher catches more beats (also bassline hits); lower only strong kicks",
                0, 100, audio.getSensitivity(), new Setter() {

            public void set(int v) {
                audio.setSensitivity(v);
            }
        });
        row = addSlider(p, c, row, "Beat gap (ms)", "Shortest time between two beats, stops double triggers",
                60, 600, audio.getBeatGap(), new Setter() {

            public void set(int v) {
                audio.setBeatGap(v);
            }
        });
        row = addSlider(p, c, row, "Gain (%)", "Input boost before analysis",
                25, 400, audio.getGain(), new Setter() {

            public void set(int v) {
                audio.setGain(v);
            }
        });
        final JCheckBox auto = new JCheckBox("Auto-gain (adapts to quiet and loud tracks)", audio.isAutoGain());
        auto.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                audio.setAutoGain(auto.isSelected());
            }
        });
        c.gridx = 1;
        c.gridy = row++;
        p.add(auto, c);
        row = addSlider(p, c, row, "Bass range (Hz)", "What counts as bass: lower = kick only, higher = kick and bassline",
                40, 400, audio.getBassHz(), new Setter() {

            public void set(int v) {
                audio.setBassHz(v);
            }
        });
        row = addSlider(p, c, row, "Smoothing", "0 = snappy, 100 = slow and flowing",
                0, 100, audio.getSmoothing(), new Setter() {

            public void set(int v) {
                audio.setSmoothing(v);
            }
        });

        getContentPane().add(p, BorderLayout.CENTER);
        pack();

        refresh = new Timer(33, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                int b = audio.getBeatCount();
                if (b != lastBeat) {
                    lastBeat = b;
                    flashUntil = System.currentTimeMillis() + 90;
                }
                float bpm = audio.getBpm();
                status.setText(audio.getStatus() + (bpm > 0 ? String.format("   ~%.0f BPM", bpm) : ""));
                meter.repaint();
            }
        });
        addWindowListener(new WindowAdapter() {

            @Override
            public void windowClosing(WindowEvent e) {
                refresh.stop();
            }
        });
    }

    /** Show the panel, starting the engine if needed */
    void open() {
        audio.use();
        inputBox.removeAllItems();
        List<String> names = audio.getInputNames();
        for (String n : names) {
            inputBox.addItem(n);
        }
        if (audio.getInputName() != null) {
            inputBox.setSelectedItem(audio.getInputName());
        }
        setLocationRelativeTo(getOwner());
        setVisible(true);
        refresh.start();
    }

    private interface Setter {

        void set(int v);
    }

    private int addSlider(JPanel p, GridBagConstraints c, int row, String name, String tip,
            int min, int max, int value, final Setter setter) {
        c.gridx = 0;
        c.gridy = row;
        final JLabel l = new JLabel(name + "  " + value);
        l.setToolTipText(tip);
        l.setPreferredSize(new Dimension(140, l.getPreferredSize().height));
        p.add(l, c);
        final String label = name;
        final JSlider s = new JSlider(min, max, Math.max(min, Math.min(max, value)));
        s.setToolTipText(tip);
        s.setPreferredSize(new Dimension(220, s.getPreferredSize().height));
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                setter.set(s.getValue());
                l.setText(label + "  " + s.getValue());
            }
        });
        c.gridx = 1;
        p.add(s, c);
        return row + 1;
    }

    /** Level / Bass / High bars and a beat light */
    private class Meter extends JComponent {

        Meter() {
            setPreferredSize(new Dimension(320, 64));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            String[] names = {"Level", "Bass", "High"};
            float[] vals = {audio.getLevel(), audio.getBass(), audio.getHigh()};
            int barX = 48, barW = getWidth() - barX - 50;
            for (int i = 0; i < 3; i++) {
                int y = 4 + i * 20;
                g.setColor(Color.DARK_GRAY);
                g.drawString(names[i], 0, y + 12);
                g.setColor(new Color(225, 225, 225));
                g.fillRoundRect(barX, y, barW, 14, 6, 6);
                g.setColor(i == 1 ? new Color(70, 70, 70) : new Color(130, 130, 130));
                g.fillRoundRect(barX, y, Math.round(barW * vals[i]), 14, 6, 6);
            }
            // Beat light
            boolean on = System.currentTimeMillis() < flashUntil;
            int cx = getWidth() - 36;
            g.setColor(on ? new Color(40, 40, 40) : new Color(220, 220, 220));
            g.fillOval(cx, 14, 30, 30);
            g.setColor(on ? Color.WHITE : Color.GRAY);
            g.setFont(getFont().deriveFont(Font.BOLD, 10f));
            g.drawString("BEAT", cx + 3, 33);
        }
    }
}
