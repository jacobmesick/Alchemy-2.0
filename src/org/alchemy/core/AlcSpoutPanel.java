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
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/** Options for the built-in Spout output (Alchemy Plus). */
class AlcSpoutPanel extends JDialog {

    private final AlcSpout spout = AlcSpout.get();
    private final JLabel status = new JLabel(" ");
    private final Timer refresh;

    AlcSpoutPanel(java.awt.Frame owner) {
        super(owner, "Spout", false);
        setResizable(false);
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 3, 3, 3);
        c.anchor = GridBagConstraints.WEST;
        c.gridx = 0;
        int row = 0;

        final JCheckBox transparent = new JCheckBox("Transparent - send only the drawing, no background", spout.isTransparent());
        transparent.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                spout.setTransparent(transparent.isSelected());
            }
        });
        c.gridy = row++;
        p.add(transparent, c);

        final JCheckBox premult = new JCheckBox("Premultiplied alpha (on for Resolume)", spout.isPremultiply());
        premult.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                spout.setPremultiply(premult.isSelected());
            }
        });
        c.gridy = row++;
        p.add(premult, c);

        final JCheckBox hd = new JCheckBox("Always 1920x1080 (canvas fitted inside)", spout.isHd());
        hd.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                spout.setHd(hd.isSelected());
            }
        });
        c.gridy = row++;
        p.add(hd, c);

        JPanel fpsRow = new JPanel(new BorderLayout(8, 0));
        final JLabel fpsLabel = new JLabel("FPS " + spout.getFps());
        final JSlider fps = new JSlider(5, 60, spout.getFps());
        fps.setPreferredSize(new Dimension(220, fps.getPreferredSize().height));
        fps.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                spout.setFps(fps.getValue());
                fpsLabel.setText("FPS " + fps.getValue());
            }
        });
        fpsRow.add(fpsLabel, BorderLayout.WEST);
        fpsRow.add(fps, BorderLayout.CENTER);
        c.gridy = row++;
        p.add(fpsRow, c);

        status.setFont(status.getFont().deriveFont(Font.PLAIN, 11f));
        c.gridy = row++;
        p.add(status, c);

        getContentPane().add(p);
        pack();
        refresh = new Timer(250, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                status.setText("Spout: " + spout.getStatus());
            }
        });
        addWindowListener(new WindowAdapter() {

            @Override
            public void windowClosing(WindowEvent e) {
                refresh.stop();
            }
        });
    }

    void open() {
        setLocationRelativeTo(getOwner());
        setVisible(true);
        refresh.start();
    }
}
