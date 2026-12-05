/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;

/**
 * Kinseam: multi-core stroke rendering.
 *
 * Java2D draws on the CPU, one thread at a time. Here the frame is cut into
 * horizontal strips and each strip is drawn on its own core (every strip draws
 * only the strokes that cross it). The result is identical to drawing in one go.
 *
 * The number of cores is a user setting (Layers window, saved in preferences),
 * so a show machine can keep cores free for Resolume, OBS or Blender.
 */
public final class AlcParallel implements AlcConstants {

    private static final java.util.prefs.Preferences PREFS =
            java.util.prefs.Preferences.userRoot().node("org/alchemy/perf");
    /** Strips thinner than this are not worth a thread */
    private static final int MIN_STRIP = 48;
    private static int cores = clamp(PREFS.getInt("cores", defaultCores()));
    private static ExecutorService pool;
    private static int poolSize = 0;
    private static boolean failed = false;

    /** A cached picture of some strokes, drawn at x, y */
    public static final class Sprite {

        final BufferedImage image;
        final int x, y;

        Sprite(BufferedImage image, int x, int y) {
            this.image = image;
            this.x = x;
            this.y = y;
        }
    }

    private AlcParallel() {
    }

    /** Cores in this computer */
    public static int maxCores() {
        return Math.max(1, Runtime.getRuntime().availableProcessors());
    }

    /** Default: half the cores (at most 8), leaving the rest for Resolume and friends */
    public static int defaultCores() {
        return Math.max(1, Math.min(8, maxCores() / 2));
    }

    private static int clamp(int n) {
        return Math.max(1, Math.min(maxCores(), n));
    }

    public static int getCores() {
        return cores;
    }

    public static void setCores(int n) {
        cores = clamp(n);
        PREFS.putInt("cores", cores);
    }

    private static synchronized ExecutorService pool(int threads) {
        if (pool == null || poolSize != threads) {
            if (pool != null) {
                pool.shutdown();
            }
            poolSize = threads;
            pool = Executors.newFixedThreadPool(threads, new ThreadFactory() {

                int n = 0;

                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "Alchemy render " + (++n));
                    t.setDaemon(true);
                    // just below the UI thread, above background work
                    t.setPriority(Math.max(Thread.MIN_PRIORITY, Thread.NORM_PRIORITY + 1));
                    return t;
                }
            });
        }
        return pool;
    }

    /**
     * Draw strokes (AlcShape) and cached pictures (Sprite) into an image, in order.
     * @param img   target image
     * @param items AlcShape or Sprite objects, bottom first
     * @param aa    anti-aliasing (Alchemy's Smoothing setting)
     * @param dx    offset added to every item (to draw into a cropped image)
     * @param dy    offset added to every item
     */
    static void paint(final BufferedImage img, final List<?> items, final boolean aa, final int dx, final int dy) {
        final int n = items.size();
        if (n == 0) {
            return;
        }
        final int w = img.getWidth(), h = img.getHeight();
        int strips = Math.min(cores, Math.max(1, h / MIN_STRIP));
        if (n < 2) {
            strips = 1;
        }
        if (strips <= 1 || failed) {
            paintStrip(img, items, null, null, aa, dx, dy, 0, h, w);
            return;
        }
        // vertical extent of every item, in image coordinates (computed once, shared by the strips)
        final float[] top = new float[n], bottom = new float[n];
        for (int i = 0; i < n; i++) {
            Object o = items.get(i);
            if (o instanceof AlcShape) {
                AlcShape s = (AlcShape) o;
                Rectangle2D b = s.drawBounds();   // mirrored copies included
                top[i] = (float) b.getMinY() + dy;
                bottom[i] = (float) b.getMaxY() + dy;
            } else {
                Sprite sp = (Sprite) o;
                top[i] = sp.y + dy;
                bottom[i] = sp.y + dy + sp.image.getHeight();
            }
        }
        // the calling (UI) thread draws the first strip itself
        List<Future<?>> jobs = new ArrayList<Future<?>>(strips);
        ExecutorService ex = pool(Math.max(1, cores - 1));
        for (int k = 1; k < strips; k++) {
            final int y0 = h * k / strips, y1 = h * (k + 1) / strips;
            jobs.add(ex.submit(new Runnable() {

                public void run() {
                    paintStrip(img, items, top, bottom, aa, dx, dy, y0, y1, w);
                }
            }));
        }
        try {
            paintStrip(img, items, top, bottom, aa, dx, dy, 0, h / strips, w);
            for (Future<?> f : jobs) {
                f.get();
            }
        } catch (Exception e) {
            // never lose a frame over threading: report once and draw on one core from now on
            failed = true;
            System.err.println("Alchemy: multi-core drawing turned off - " + e);
            for (Future<?> f : jobs) {
                try {
                    f.get();
                } catch (Exception ignore) {
                }
            }
            paintStrip(img, items, null, null, aa, dx, dy, 0, h, w);
        }
    }

    private static void paintStrip(BufferedImage img, List<?> items, float[] top, float[] bottom,
            boolean aa, int dx, int dy, int y0, int y1, int w) {
        Graphics2D g = img.createGraphics();
        try {
            g.clipRect(0, y0, w, y1 - y0);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    aa ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);
            g.translate(dx, dy);
            for (int i = 0, n = items.size(); i < n; i++) {
                if (top != null && (bottom[i] < y0 || top[i] > y1)) {
                    continue;
                }
                Object o = items.get(i);
                if (o instanceof AlcShape) {
                    drawShape(g, (AlcShape) o);
                } else {
                    Sprite sp = (Sprite) o;
                    g.drawImage(sp.image, sp.x, sp.y, null);
                }
            }
        } finally {
            g.dispose();
        }
    }

    /** One stroke, exactly as the canvas draws it */
    static void drawShape(Graphics2D g, AlcShape s) {
        // Kinseam fast dots: stamp pre-drawn dots instead of filling thousands of tiny outlines
        if (s.dots != null && s.style != STYLE_STROKE && AlcDotSprites.draw(g, s)) {
            return;
        }
        g.setPaint(s.getPaint());
        if (s.style == STYLE_STROKE) {
            g.setStroke(new BasicStroke(s.lineWidth, BasicStroke.CAP_ROUND, BasicStroke.JOIN_BEVEL));
            g.draw(s.path);
        } else {
            g.fill(s.path);
        }
        // Kinseam Live Mirror: the same stroke again through each mirror transform
        java.awt.geom.AffineTransform[] m = s.mirror;
        if (m != null) {
            java.awt.geom.AffineTransform saved = g.getTransform();
            for (java.awt.geom.AffineTransform t : m) {
                g.transform(t);
                if (s.style == STYLE_STROKE) {
                    g.draw(s.path);
                } else {
                    g.fill(s.path);
                }
                g.setTransform(saved);
            }
        }
    }
}
