/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Minimal SVG reader for Alchemy 2.0 stamps: reads the outlines of path, rect,
 * circle, ellipse, line, polyline and polygon elements, including group and
 * element transforms. Styles, text, gradients and images are ignored.
 */
public final class AlcSvg {

    private AlcSvg() {
    }

    /** Every drawable element of the file as its own outline (in document coordinates). */
    public static List<GeneralPath> read(File file) {
        List<GeneralPath> out = new ArrayList<GeneralPath>();
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(false);
            f.setValidating(false);
            // Never fetch DTDs or external entities
            trySet(f, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            trySet(f, "http://xml.org/sax/features/external-general-entities", false);
            trySet(f, "http://xml.org/sax/features/external-parameter-entities", false);
            f.setExpandEntityReferences(false);
            DocumentBuilder b = f.newDocumentBuilder();
            Document doc = b.parse(file);
            walk(doc.getDocumentElement(), new AffineTransform(), out);
        } catch (Exception ex) {
            System.out.println("SVG: could not read " + file.getName() + " - " + ex.getMessage());
        }
        return out;
    }

    private static void trySet(DocumentBuilderFactory f, String feature, boolean v) {
        try {
            f.setFeature(feature, v);
        } catch (Exception ex) {
        }
    }

    private static void walk(Element e, AffineTransform parent, List<GeneralPath> out) {
        String tag = local(e.getTagName());
        if (tag.equals("defs") || tag.equals("clipPath") || tag.equals("mask") || tag.equals("symbol")
                || tag.equals("pattern") || tag.equals("marker") || tag.equals("style") || tag.equals("metadata")) {
            return;
        }
        if ("none".equals(e.getAttribute("display"))) {
            return;
        }
        AffineTransform t = new AffineTransform(parent);
        String tr = e.getAttribute("transform");
        if (tr.length() > 0) {
            t.concatenate(parseTransform(tr));
        }
        Shape s = null;
        try {
            if (tag.equals("path")) {
                s = parsePath(e.getAttribute("d"));
            } else if (tag.equals("rect")) {
                float w = num(e, "width"), h = num(e, "height");
                float rx = num(e, "rx"), ry = num(e, "ry");
                if (rx == 0) {
                    rx = ry;
                }
                if (ry == 0) {
                    ry = rx;
                }
                s = rx > 0 ? new RoundRectangle2D.Float(num(e, "x"), num(e, "y"), w, h, rx * 2, ry * 2)
                        : new Rectangle2D.Float(num(e, "x"), num(e, "y"), w, h);
            } else if (tag.equals("circle")) {
                float r = num(e, "r");
                s = new Ellipse2D.Float(num(e, "cx") - r, num(e, "cy") - r, r * 2, r * 2);
            } else if (tag.equals("ellipse")) {
                float rx = num(e, "rx"), ry = num(e, "ry");
                s = new Ellipse2D.Float(num(e, "cx") - rx, num(e, "cy") - ry, rx * 2, ry * 2);
            } else if (tag.equals("line")) {
                GeneralPath p = new GeneralPath();
                p.moveTo(num(e, "x1"), num(e, "y1"));
                p.lineTo(num(e, "x2"), num(e, "y2"));
                s = p;
            } else if (tag.equals("polyline") || tag.equals("polygon")) {
                float[] v = numbers(e.getAttribute("points"));
                if (v.length >= 4) {
                    GeneralPath p = new GeneralPath();
                    p.moveTo(v[0], v[1]);
                    for (int i = 2; i + 1 < v.length; i += 2) {
                        p.lineTo(v[i], v[i + 1]);
                    }
                    if (tag.equals("polygon")) {
                        p.closePath();
                    }
                    s = p;
                }
            }
        } catch (Exception ex) {
            s = null;
        }
        if (s != null) {
            GeneralPath gp = new GeneralPath(s);
            gp.transform(t);
            if (gp.getBounds2D().getWidth() > 0 || gp.getBounds2D().getHeight() > 0) {
                out.add(gp);
            }
        }
        NodeList kids = e.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            Node n = kids.item(i);
            if (n instanceof Element) {
                walk((Element) n, t, out);
            }
        }
    }

    private static String local(String tag) {
        int c = tag.indexOf(':');
        return c >= 0 ? tag.substring(c + 1) : tag;
    }

    private static float num(Element e, String attr) {
        String v = e.getAttribute(attr).trim();
        if (v.length() == 0) {
            return 0;
        }
        Matcher m = NUMBER.matcher(v);
        return m.find() ? Float.parseFloat(m.group()) : 0;
    }
    private static final Pattern NUMBER = Pattern.compile("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?");

    private static float[] numbers(String s) {
        Matcher m = NUMBER.matcher(s);
        List<Float> l = new ArrayList<Float>();
        while (m.find()) {
            l.add(Float.parseFloat(m.group()));
        }
        float[] a = new float[l.size()];
        for (int i = 0; i < a.length; i++) {
            a[i] = l.get(i);
        }
        return a;
    }

    static AffineTransform parseTransform(String s) {
        AffineTransform t = new AffineTransform();
        Matcher m = Pattern.compile("(\\w+)\\s*\\(([^)]*)\\)").matcher(s);
        while (m.find()) {
            String op = m.group(1);
            float[] v = numbers(m.group(2));
            if (op.equals("matrix") && v.length == 6) {
                t.concatenate(new AffineTransform(v[0], v[1], v[2], v[3], v[4], v[5]));
            } else if (op.equals("translate") && v.length >= 1) {
                t.translate(v[0], v.length > 1 ? v[1] : 0);
            } else if (op.equals("scale") && v.length >= 1) {
                t.scale(v[0], v.length > 1 ? v[1] : v[0]);
            } else if (op.equals("rotate") && v.length >= 1) {
                if (v.length >= 3) {
                    t.rotate(Math.toRadians(v[0]), v[1], v[2]);
                } else {
                    t.rotate(Math.toRadians(v[0]));
                }
            } else if (op.equals("skewX") && v.length >= 1) {
                t.shear(Math.tan(Math.toRadians(v[0])), 0);
            } else if (op.equals("skewY") && v.length >= 1) {
                t.shear(0, Math.tan(Math.toRadians(v[0])));
            }
        }
        return t;
    }

    // ------------------------------------------------------------- path data
    private static final Pattern TOKEN = Pattern.compile("[MmZzLlHhVvCcSsQqTtAa]|[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?");

    /** Parse SVG path data ("d" attribute) into a GeneralPath. */
    public static GeneralPath parsePath(String d) {
        List<String> tok = new ArrayList<String>();
        Matcher m = TOKEN.matcher(d);
        while (m.find()) {
            tok.add(m.group());
        }
        GeneralPath p = new GeneralPath();
        float x = 0, y = 0, sx = 0, sy = 0;     // current and subpath start
        float cx = 0, cy = 0;                   // last control point
        char cmd = 0, prev = 0;
        int i = 0;
        while (i < tok.size()) {
            String t = tok.get(i);
            if (Character.isLetter(t.charAt(0)) && t.charAt(0) != 'e' && t.charAt(0) != 'E') {
                cmd = t.charAt(0);
                i++;
                if (cmd == 'Z' || cmd == 'z') {
                    p.closePath();
                    x = sx;
                    y = sy;
                    prev = cmd;
                    continue;
                }
            } else if (cmd == 0) {
                break;
            }
            boolean rel = Character.isLowerCase(cmd);
            float ox = rel ? x : 0, oy = rel ? y : 0;
            switch (Character.toUpperCase(cmd)) {
                case 'M':
                    x = ox + f(tok, i++);
                    y = oy + f(tok, i++);
                    p.moveTo(x, y);
                    sx = x;
                    sy = y;
                    cmd = rel ? 'l' : 'L';    // following pairs are lines
                    break;
                case 'L':
                    x = ox + f(tok, i++);
                    y = oy + f(tok, i++);
                    p.lineTo(x, y);
                    break;
                case 'H':
                    x = ox + f(tok, i++);
                    p.lineTo(x, y);
                    break;
                case 'V':
                    y = oy + f(tok, i++);
                    p.lineTo(x, y);
                    break;
                case 'C': {
                    float x1 = ox + f(tok, i++), y1 = oy + f(tok, i++);
                    cx = ox + f(tok, i++);
                    cy = oy + f(tok, i++);
                    x = ox + f(tok, i++);
                    y = oy + f(tok, i++);
                    p.curveTo(x1, y1, cx, cy, x, y);
                    break;
                }
                case 'S': {
                    boolean smooth = "CcSs".indexOf(prev) >= 0;
                    float x1 = smooth ? 2 * x - cx : x, y1 = smooth ? 2 * y - cy : y;
                    cx = ox + f(tok, i++);
                    cy = oy + f(tok, i++);
                    x = ox + f(tok, i++);
                    y = oy + f(tok, i++);
                    p.curveTo(x1, y1, cx, cy, x, y);
                    break;
                }
                case 'Q':
                    cx = ox + f(tok, i++);
                    cy = oy + f(tok, i++);
                    x = ox + f(tok, i++);
                    y = oy + f(tok, i++);
                    p.quadTo(cx, cy, x, y);
                    break;
                case 'T': {
                    boolean smooth = "QqTt".indexOf(prev) >= 0;
                    cx = smooth ? 2 * x - cx : x;
                    cy = smooth ? 2 * y - cy : y;
                    x = ox + f(tok, i++);
                    y = oy + f(tok, i++);
                    p.quadTo(cx, cy, x, y);
                    break;
                }
                case 'A': {
                    float rx = f(tok, i++), ry = f(tok, i++), rot = f(tok, i++);
                    boolean large = f(tok, i++) != 0, sweep = f(tok, i++) != 0;
                    float nx = ox + f(tok, i++), ny = oy + f(tok, i++);
                    arcTo(p, x, y, rx, ry, rot, large, sweep, nx, ny);
                    x = nx;
                    y = ny;
                    break;
                }
                default:
                    i++;
            }
            prev = cmd;
        }
        return p;
    }

    private static float f(List<String> tok, int i) {
        return i < tok.size() ? Float.parseFloat(tok.get(i)) : 0;
    }

    /** SVG elliptical arc to Java (endpoint -> centre parameterisation). */
    private static void arcTo(GeneralPath p, float x0, float y0, float rx, float ry, float angle,
            boolean large, boolean sweep, float x, float y) {
        if (rx == 0 || ry == 0) {
            p.lineTo(x, y);
            return;
        }
        double dx2 = (x0 - x) / 2.0, dy2 = (y0 - y) / 2.0;
        double a = Math.toRadians(angle % 360.0), cos = Math.cos(a), sin = Math.sin(a);
        double x1 = cos * dx2 + sin * dy2, y1 = -sin * dx2 + cos * dy2;
        rx = Math.abs(rx);
        ry = Math.abs(ry);
        double Prx = rx * rx, Pry = ry * ry, Px1 = x1 * x1, Py1 = y1 * y1;
        double check = Px1 / Prx + Py1 / Pry;
        if (check > 1) {
            rx = (float) (Math.sqrt(check) * rx);
            ry = (float) (Math.sqrt(check) * ry);
            Prx = rx * rx;
            Pry = ry * ry;
        }
        double sign = (large == sweep) ? -1 : 1;
        double sq = ((Prx * Pry) - (Prx * Py1) - (Pry * Px1)) / ((Prx * Py1) + (Pry * Px1));
        sq = sq < 0 ? 0 : sq;
        double coef = sign * Math.sqrt(sq);
        double cx1 = coef * ((rx * y1) / ry), cy1 = coef * -((ry * x1) / rx);
        double cx = (x0 + x) / 2.0 + (cos * cx1 - sin * cy1);
        double cy = (y0 + y) / 2.0 + (sin * cx1 + cos * cy1);
        double ux = (x1 - cx1) / rx, uy = (y1 - cy1) / ry, vx = (-x1 - cx1) / rx, vy = (-y1 - cy1) / ry;
        double n = Math.sqrt(ux * ux + uy * uy);
        double start = Math.toDegrees((uy < 0 ? -1 : 1) * Math.acos(ux / n));
        n = Math.sqrt((ux * ux + uy * uy) * (vx * vx + vy * vy));
        double extent = Math.toDegrees((ux * vy - uy * vx < 0 ? -1 : 1) * Math.acos(Math.max(-1, Math.min(1, (ux * vx + uy * vy) / n))));
        if (!sweep && extent > 0) {
            extent -= 360;
        } else if (sweep && extent < 0) {
            extent += 360;
        }
        Arc2D.Double arc = new Arc2D.Double(cx - rx, cy - ry, rx * 2, ry * 2, -start, -extent, Arc2D.OPEN);
        GeneralPath gp = new GeneralPath(AffineTransform.getRotateInstance(a, cx, cy).createTransformedShape(arc));
        p.append(gp, true);
    }
}
