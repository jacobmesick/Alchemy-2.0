/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** Small "MIDI learn" window for the Freeze button (right-click Freeze). */
final class AlcFreezeLearn {

    private AlcFreezeLearn() {
    }

    static void show(JComponent near) {
        final JDialog d = new JDialog(Alchemy.window, "Freeze - MIDI button", false);
        final JLabel status = new JLabel();
        final JLabel device = new JLabel();
        final AlcLive live = AlcLive.get();
        final AlcMidi midi = AlcMidi.get();
        final Runnable refresh = new Runnable() {

            public void run() {
                status.setText("Freeze button: " + AlcMidi.describe(live.getMidiControl()) + "   (keyboard: Enter)");
                device.setText("MIDI: " + midi.getStatus());
            }
        };

        final JButton learn = new JButton("Learn");
        learn.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                status.setText("Press a button on your controller...");
                midi.learnNext(new AlcMidi.Listener() {

                    public void control(final int id, int value) {
                        SwingUtilities.invokeLater(new Runnable() {

                            public void run() {
                                live.setMidiControl(id);
                                refresh.run();
                            }
                        });
                    }
                });
                device.setText("MIDI: " + midi.getStatus());
            }
        });
        JButton clear = new JButton("Clear");
        clear.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                midi.cancelLearn();
                live.setMidiControl(-1);
                refresh.run();
            }
        });
        JButton close = new JButton("Close");
        close.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                d.dispose();
            }
        });
        d.addWindowListener(new WindowAdapter() {

            @Override
            public void windowClosed(WindowEvent e) {
                midi.cancelLearn();
            }
        });

        JPanel text = new JPanel();
        text.setLayout(new BoxLayout(text, BoxLayout.PAGE_AXIS));
        text.add(new JLabel("<html>Freeze bakes every live (moving) stroke into a normal,<br>"
                + "permanent shape. Learn a MIDI button to trigger it hands-free.</html>"));
        text.add(javax.swing.Box.createVerticalStrut(8));
        text.add(status);
        text.add(device);
        JPanel buttons = new JPanel();
        buttons.add(learn);
        buttons.add(clear);
        buttons.add(close);
        JPanel root = new JPanel(new java.awt.BorderLayout(0, 8));
        root.setBorder(BorderFactory.createEmptyBorder(12, 12, 8, 12));
        root.add(text, java.awt.BorderLayout.CENTER);
        root.add(buttons, java.awt.BorderLayout.SOUTH);
        d.setContentPane(root);
        refresh.run();
        d.pack();
        d.setLocationRelativeTo(near);
        d.setVisible(true);
        // keep the device line fresh while open
        new Timer(500, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!d.isDisplayable()) {
                    ((Timer) e.getSource()).stop();
                } else if (!status.getText().startsWith("Press")) {
                    refresh.run();
                }
            }
        }).start();
    }
}
