/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.*;
import java.awt.event.*;
import java.util.prefs.Preferences;

/**
 * Kinseam: windows open where they were left.
 *
 * Every window saves its place as soon as it is moved or resized (not only on a clean
 * quit), so a crash or a forced close still keeps it. A saved place is used only if it
 * is still on one of the screens - unplug a monitor and the window comes back centred.
 */
final class AlcWindowMemory {

    private static final Preferences P = Preferences.userRoot().node("org/alchemy/windows");

    private AlcWindowMemory() {
    }

    /** Save this window's place under key whenever it moves or changes size. */
    static void remember(final Window w, final String key) {
        w.addComponentListener(new ComponentAdapter() {

            @Override
            public void componentMoved(ComponentEvent e) {
                save(w, key);
            }

            @Override
            public void componentResized(ComponentEvent e) {
                save(w, key);
            }
        });
    }

    private static void save(Window w, String key) {
        if (!w.isShowing()) {
            return;
        }
        if (w instanceof Frame && (((Frame) w).getExtendedState() & Frame.MAXIMIZED_BOTH) != 0) {
            return;   // keep the normal-size place; maximised is saved separately
        }
        Rectangle b = w.getBounds();
        P.putInt(key + ".x", b.x);
        P.putInt(key + ".y", b.y);
        P.putInt(key + ".w", b.width);
        P.putInt(key + ".h", b.height);
        flushSoon();
    }

    /**
     * Put a window back where it was last time.
     * @param withSize also restore its size (for windows the user can resize)
     * @return false if nothing usable was saved - centre it yourself
     */
    static boolean restore(Window w, String key, boolean withSize) {
        int x = P.getInt(key + ".x", Integer.MIN_VALUE), y = P.getInt(key + ".y", Integer.MIN_VALUE);
        if (x == Integer.MIN_VALUE || !onScreen(x, y)) {
            return false;
        }
        int width = P.getInt(key + ".w", -1), height = P.getInt(key + ".h", -1);
        if (withSize && width > 50 && height > 50) {
            w.setBounds(x, y, width, height);
        } else {
            w.setLocation(x, y);
        }
        return true;
    }

    /** Open a tool window at its last place, or centred on the main window the first time */
    static void place(Window w, String key, boolean withSize) {
        if (!restore(w, key, withSize)) {
            w.setLocationRelativeTo(w.getOwner() != null ? w.getOwner() : Alchemy.window);
        }
    }

    private static javax.swing.Timer flusher;

    /** Write the saved places to disk a moment after the last move */
    static void flushSoon() {
        if (flusher == null) {
            flusher = new javax.swing.Timer(800, new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    try {
                        // every Kinseam setting node (windows, brush panel, preferences...)
                        Preferences.userRoot().node("org/alchemy").flush();
                        AlcPreferences.prefs.flush();
                    } catch (Exception ex) {
                    }
                }
            });
            flusher.setRepeats(false);
        }
        flusher.restart();
    }

    static void putBoolean(String key, boolean v) {
        P.putBoolean(key, v);
    }

    static boolean getBoolean(String key, boolean def) {
        return P.getBoolean(key, def);
    }

    /** Is the top-left corner (with a little of the title bar) on a screen? */
    static boolean onScreen(int x, int y) {
        for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            if (d.getDefaultConfiguration().getBounds().contains(x + 40, y + 10)) {
                return true;
            }
        }
        return false;
    }
}
