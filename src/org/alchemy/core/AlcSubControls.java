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
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/** Small helpers so Alchemy 2.0 brushes can build their sub-toolbar in one line per control. */
public final class AlcSubControls {

    /** Receives a slider value, or 1/0 for a toggle. */
    public interface Setter {

        void set(int v);
    }

    private AlcSubControls() {
    }

    public static AlcSubSlider slider(String name, String tip, int min, int max, int value, final Setter setter) {
        final AlcSubSlider s = new AlcSubSlider(name, min, max, value);
        s.setToolTipText(tip);
        s.addChangeListener(new ChangeListener() {

            public void stateChanged(ChangeEvent e) {
                setter.set(s.getValue());
            }
        });
        return s;
    }

    public static AlcSubToggleButton toggle(String name, String tip, boolean on, final Setter setter) {
        final AlcSubToggleButton b = new AlcSubToggleButton(name, null);
        b.setSelected(on);
        b.setToolTipText(tip);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setter.set(b.isSelected() ? 1 : 0);
            }
        });
        return b;
    }
}
