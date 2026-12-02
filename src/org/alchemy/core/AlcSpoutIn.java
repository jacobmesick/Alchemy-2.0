/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.prefs.Preferences;
import javax.swing.SwingUtilities;
import org.alchemy.spout.SpoutBridge;

/**
 * Spout input for Alchemy 2.0: live video from another app (a Resolume layer,
 * Blender, a camera app...) shown behind the canvas, so you draw on top of
 * moving pictures. Choose the sender in the Spout window (right-click Spout).
 * Frames are read on their own thread and only repaint the canvas, so the
 * strokes are not re-rendered for every video frame.
 */
public final class AlcSpoutIn {

    private static final AlcSpoutIn INSTANCE = new AlcSpoutIn();

    public static AlcSpoutIn get() {
        return INSTANCE;
    }

    private final Preferences prefs = Preferences.userRoot().node("org/alchemy/spoutin");
    private volatile boolean running = false;
    private volatile String wanted;          // "" = active sender
    private volatile String status = "Off";
    private volatile String connected = "";
    private Thread thread;
    private int fps = 30;

    private AlcSpoutIn() {
        wanted = prefs.get("sender", "");
    }

    public boolean isRunning() {
        return running;
    }

    public String getStatus() {
        return status;
    }

    public String getSenderWanted() {
        return wanted;
    }

    /** Sender to receive from ("" = whichever is active). Restarts if running. */
    public void setSender(String name) {
        wanted = name == null ? "" : name;
        prefs.put("sender", wanted);
        if (running) {
            stop();
            start();
        }
    }

    /** Spout senders running now (empty if Spout is not available). */
    public String[] listSenders() {
        if (!SpoutBridge.load()) {
            return new String[0];
        }
        long h = 0;
        try {
            h = SpoutBridge.rxCreate("");
            if (h == 0) {
                return new String[0];
            }
            String[] s = SpoutBridge.senders(h);
            return s == null ? new String[0] : s;
        } catch (Throwable t) {
            return new String[0];
        } finally {
            if (h != 0) {
                try {
                    SpoutBridge.rxRelease(h);
                } catch (Throwable t) {
                }
            }
        }
    }

    public synchronized boolean start() {
        if (running) {
            return true;
        }
        if (!SpoutBridge.load()) {
            status = "Spout not available: " + SpoutBridge.getLoadError();
            return false;
        }
        running = true;
        thread = new Thread(new Runnable() {

            public void run() {
                loop();
            }
        }, "Alchemy Spout input");
        thread.setDaemon(true);
        thread.start();
        return true;
    }

    public synchronized void stop() {
        running = false;
        if (thread != null) {
            try {
                thread.join(1000);
            } catch (InterruptedException ex) {
            }
            thread = null;
        }
        status = "Off";
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                if (Alchemy.canvas != null) {
                    Alchemy.canvas.setLiveBackground(null);
                }
            }
        });
    }

    private void loop() {
        long h = 0;
        try {
            h = SpoutBridge.rxCreate(wanted);
        } catch (Throwable t) {
            status = "Spout input failed: " + t;
            running = false;
            return;
        }
        if (h == 0) {
            status = "Spout input: DirectX 11 not available";
            running = false;
            return;
        }
        int w = 0, ht = 0;
        int[] pixels = new int[0];
        // two images: one being shown while the next is filled
        BufferedImage[] frames = new BufferedImage[2];
        int which = 0;
        status = "Waiting for " + (wanted.length() == 0 ? "a Spout sender" : "\"" + wanted + "\"");
        try {
            while (running) {
                long t0 = System.currentTimeMillis();
                if (w > 0 && frames[which] == null) {
                    frames[0] = new BufferedImage(w, ht, BufferedImage.TYPE_INT_RGB);
                    frames[1] = new BufferedImage(w, ht, BufferedImage.TYPE_INT_RGB);
                }
                int[] target = w > 0 ? ((DataBufferInt) frames[which].getRaster().getDataBuffer()).getData() : pixels;
                int r = SpoutBridge.rxReceive(h, target, w, ht);
                if (r == 2) {
                    w = SpoutBridge.rxWidth(h);
                    ht = SpoutBridge.rxHeight(h);
                    frames[0] = frames[1] = null;
                    if (w > 0 && ht > 0) {
                        frames[0] = new BufferedImage(w, ht, BufferedImage.TYPE_INT_RGB);
                        frames[1] = new BufferedImage(w, ht, BufferedImage.TYPE_INT_RGB);
                    }
                } else if (r == 1 && w > 0) {
                    connected = SpoutBridge.rxSenderName(h);
                    status = "Receiving \"" + connected + "\" " + w + "x" + ht;
                    final BufferedImage show = frames[which];
                    which = 1 - which;
                    SwingUtilities.invokeLater(new Runnable() {

                        public void run() {
                            if (running && Alchemy.canvas != null) {
                                Alchemy.canvas.setLiveBackground(show);
                            }
                        }
                    });
                } else if (r == 0) {
                    status = "Waiting for " + (wanted.length() == 0 ? "a Spout sender" : "\"" + wanted + "\"");
                }
                long wait = 1000 / fps - (System.currentTimeMillis() - t0);
                if (wait > 0) {
                    Thread.sleep(wait);
                }
            }
        } catch (Throwable t) {
            status = "Spout input stopped: " + t;
        } finally {
            try {
                SpoutBridge.rxRelease(h);
            } catch (Throwable t) {
            }
            running = false;
        }
    }
}
