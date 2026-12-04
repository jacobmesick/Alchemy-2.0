/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Stamp shapes for Kinseam brushes, read from the "shapes" folder:
 * every path in a PDF is its own stamp (Alchemy's usual rule) and every SVG
 * file is one stamp (all of its elements together). Stamps are centred on 0,0
 * and scaled so their larger side is 1, ready to be transformed into place.
 * Built-in shapes are used when the folder is empty.
 */
public final class AlcStamps {

    private static List<GeneralPath> cache;
    private static long cacheStamp = -1;
    /** Kinseam: when the folder was last looked at - not on every single stamp */
    private static long lastCheck = 0;

    private AlcStamps() {
    }

    /** Kinseam: read the folder again on the next stamp (after shapes were added) */
    public static synchronized void reload() {
        lastCheck = 0;
        cache = null;
    }

    /** All stamps (cached; re-read when the folder changes). */
    public static synchronized List<GeneralPath> get() {
        File dir = new File("shapes");
        long now = System.currentTimeMillis();
        if (cache != null && now - lastCheck < 2000) {
            return cache;
        }
        lastCheck = now;
        long stamp = folderStamp(dir);
        if (cache == null || stamp != cacheStamp) {
            cache = Collections.unmodifiableList(load(dir));
            cacheStamp = stamp;
        }
        return cache;
    }

    private static long folderStamp(File dir) {
        long s = 17;
        if (!dir.isDirectory()) {
            return s;
        }
        File[] files = AlcUtil.listFilesAsArray(dir, null, true);
        if (files != null) {
            for (File f : files) {
                s = s * 31 + f.lastModified() + f.getName().hashCode();
            }
        }
        return s;
    }

    private static List<GeneralPath> load(File dir) {
        List<GeneralPath> out = new ArrayList<GeneralPath>();
        File[] files = dir.exists() ? AlcUtil.listFilesAsArray(dir, null, true) : null;
        if (files != null) {
            Arrays.sort(files);
            for (File f : files) {
                String n = f.getName().toLowerCase();
                try {
                    if (n.endsWith(".pdf")) {
                        Collection<AlcShape> shapes = AlcUtil.getPDFShapes(f, true, 0);
                        if (shapes != null) {
                            for (AlcShape s : shapes) {
                                add(out, new GeneralPath(s.getPath()));
                            }
                        }
                    } else if (n.endsWith(".svg")) {
                        List<GeneralPath> parts = AlcSvg.read(f);
                        if (!parts.isEmpty()) {
                            GeneralPath all = new GeneralPath(GeneralPath.WIND_EVEN_ODD);
                            for (GeneralPath p : parts) {
                                all.append(p, false);
                            }
                            add(out, all);
                        }
                    }
                } catch (Exception ex) {
                    System.out.println("Stamps: skipped " + f.getName() + " - " + ex);
                }
            }
        }
        if (out.isEmpty()) {
            out.addAll(builtIn());
        }
        return out;
    }

    /** Centre on 0,0 and scale to unit size. Tiny or empty shapes are skipped. */
    private static void add(List<GeneralPath> out, GeneralPath p) {
        Rectangle2D b = p.getBounds2D();
        double size = Math.max(b.getWidth(), b.getHeight());
        if (size < 0.5) {
            return;
        }
        AffineTransform t = new AffineTransform();
        t.scale(1 / size, 1 / size);
        t.translate(-b.getCenterX(), -b.getCenterY());
        p.transform(t);
        out.add(p);
    }

    /** Star, circle, triangle, diamond and a 4-point spark. */
    public static List<GeneralPath> builtIn() {
        List<GeneralPath> l = new ArrayList<GeneralPath>();
        l.add(star(5, 0.5, 0.2));
        l.add(new GeneralPath(new java.awt.geom.Ellipse2D.Double(-0.5, -0.5, 1, 1)));
        l.add(star(3, 0.5, 0.25));
        l.add(star(2, 0.5, 0.3));
        l.add(star(4, 0.5, 0.08));
        return l;
    }

    private static GeneralPath star(int points, double outer, double inner) {
        GeneralPath p = new GeneralPath();
        for (int i = 0; i < points * 2; i++) {
            double r = i % 2 == 0 ? outer : inner;
            double a = -Math.PI / 2 + i * Math.PI / points;
            double x = Math.cos(a) * r, y = Math.sin(a) * r;
            if (i == 0) {
                p.moveTo((float) x, (float) y);
            } else {
                p.lineTo((float) x, (float) y);
            }
        }
        p.closePath();
        return p;
    }
}
