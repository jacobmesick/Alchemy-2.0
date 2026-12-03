/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Alchemy 2.0 (community edition)
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * Alchemy 2.0: live readouts on the right of the menu bar, like Resolume's
 * status area: BPM, frames per second, frame time, strokes against the
 * Layers limit, and memory. A readout turns amber, then red, as it nears its limit.
 */
class AlcStatus extends JPanel {

    private static final Color OK = AlcTheme.pick(new Color(60, 60, 60), AlcTheme.TEXT_DIM);
    private static final Color WARN = new Color(255, 176, 32);
    private static final Color BAD = new Color(255, 72, 64);
    private final JLabel bpm = item("BPM --", "Tempo heard by Audio (turn Audio on to follow the music)");
    private final JLabel fps = item("FPS --", "Frames drawn per second on screen");
    private final JLabel ms = item("-- ms", "Time to draw one frame. 16.7 ms is the budget for 60 frames/s");
    private final JLabel strokes = item("Strokes --", "Strokes on the canvas, and the Layers limit when it is on");
    private final JLabel mem = item("Mem --", "Memory Alchemy is using, out of what Java allows it");

    AlcStatus() {
        super(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
        add(bpm);
        add(fps);
        add(ms);
        add(strokes);
        add(mem);
        Timer t = new Timer(500, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                refresh();
            }
        });
        t.start();
        refresh();
    }

    private JLabel item(String text, String tip) {
        JLabel l = new JLabel(text);
        l.setFont(l.getFont().deriveFont(Font.PLAIN, 11f));
        l.setForeground(OK);
        l.setToolTipText(tip);
        return l;
    }

    private static void level(JLabel l, float fraction) {
        l.setForeground(fraction >= 0.95f ? BAD : fraction >= 0.8f ? WARN : OK);
    }

    private void refresh() {
        // BPM
        AlcAudio audio = AlcAudio.get();
        float b = audio.isRunning() ? audio.getBpm() : 0;
        bpm.setText(b > 0 ? String.format("BPM %.0f", b) : "BPM --");

        // Frames per second (screen repaints) and the cost of each frame
        float f = AlcPerf.getRepaintsPerSecond();
        float r = AlcPerf.getRendersPerSecond(), each = AlcPerf.getMsPerRender();
        fps.setText(String.format("FPS %.0f", f));
        ms.setText(r > 0.5f ? String.format("%.1f ms", each) : "-- ms");
        // busy when drawing takes most of the 16.7 ms frame budget
        level(ms, r > 0.5f ? each / 16.7f : 0);
        fps.setForeground(OK);

        // Strokes against the Layers limit
        AlcLayerLimit lim = AlcLayerLimit.get();
        int n = lim.getStrokeCount();
        if (lim.isEnabled()) {
            strokes.setText("Strokes " + n + "/" + lim.getLimit());
            // at the limit the oldest strokes are being removed: amber, not red
            level(strokes, Math.min(0.9f, n / (float) lim.getLimit()));
        } else {
            strokes.setText("Strokes " + n);
            strokes.setForeground(OK);
        }

        // Memory
        Runtime rt = Runtime.getRuntime();
        long used = rt.totalMemory() - rt.freeMemory(), max = rt.maxMemory();
        mem.setText(String.format("Mem %d%%", Math.round(100.0 * used / max)));
        level(mem, used / (float) max);
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }
}
