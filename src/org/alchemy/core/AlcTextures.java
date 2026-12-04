/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import javax.imageio.ImageIO;
import javax.swing.AbstractAction;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;

/**
 * Background textures for Kinseam. Any PNG or JPG in the "textures" folder
 * (next to the "shapes" folder) appears in View > Textures; the chosen one is
 * scaled to cover the canvas. Drop your own images in that folder - the menu
 * re-reads it every time it opens.
 */
final class AlcTextures {

    private AlcTextures() {
    }

    static File folder() {
        File f = new File("textures");
        if (!f.exists()) {
            f.mkdirs();
        }
        return f;
    }

    static File[] list() {
        File[] files = folder().listFiles();
        if (files == null) {
            return new File[0];
        }
        java.util.List<File> out = new java.util.ArrayList<File>();
        for (File f : files) {
            String n = f.getName().toLowerCase();
            if (f.isFile() && !n.startsWith(".") && (n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg"))) {
                out.add(f);
            }
        }
        File[] arr = out.toArray(new File[out.size()]);
        Arrays.sort(arr);
        return arr;
    }

    /** Nice menu name: "dark-stone.jpg" -> "Dark Stone" */
    static String title(File f) {
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        if (dot > 0) {
            n = n.substring(0, dot);
        }
        n = n.replace('-', ' ').replace('_', ' ');
        StringBuilder sb = new StringBuilder();
        boolean up = true;
        for (char c : n.toCharArray()) {
            sb.append(up ? Character.toUpperCase(c) : c);
            up = c == ' ';
        }
        return sb.toString();
    }

    /** Load a texture and set it as the canvas background, scaled to cover the canvas. */
    static boolean apply(File f) {
        BufferedImage src;
        try {
            src = ImageIO.read(f);
        } catch (Exception ex) {
            return false;
        }
        if (src == null) {
            return false;
        }
        Rectangle r = Alchemy.canvas.getVisibleRect();
        int w = Math.max(1, r.width), h = Math.max(1, r.height);
        double s = Math.max(w / (double) src.getWidth(), h / (double) src.getHeight());
        int sw = (int) Math.ceil(src.getWidth() * s), sh = (int) Math.ceil(src.getHeight() * s);
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(src, (w - sw) / 2, (h - sh) / 2, sw, sh, null);
        g.dispose();
        Alchemy.canvas.setImageLocation(0, 0);
        Alchemy.canvas.setImageDisplay(true);
        Alchemy.canvas.setImage(img);
        Alchemy.canvas.redraw(true);
        return true;
    }

    /** The stamp shapes folder (PDF and SVG), created if missing. */
    static File shapesFolder() {
        File f = new File("shapes");
        if (!f.exists()) {
            f.mkdirs();
        }
        return f;
    }

    /** Open a folder in Explorer / Finder. */
    static void openFolder(File dir) {
        try {
            java.awt.Desktop.getDesktop().open(dir.getAbsoluteFile());
        } catch (Exception ex) {
            AlcUtil.showConfirmDialog("Folder", "<html>Could not open the folder:<br>" + dir.getAbsolutePath() + "</html>");
        }
    }

    /** View > Textures menu, rebuilt from the folder each time it opens. */
    static JMenu createMenu() {
        final JMenu menu = new JMenu("Textures");
        menu.setFont(AlcConstants.FONT_MEDIUM);
        menu.addMenuListener(new MenuListener() {

            public void menuSelected(MenuEvent e) {
                menu.removeAll();
                File[] files = list();
                for (final File f : files) {
                    JMenuItem item = new JMenuItem(new AbstractAction(title(f)) {

                        public void actionPerformed(ActionEvent ev) {
                            if (!apply(f)) {
                                AlcUtil.showConfirmDialogFromBundle("imageErrorDialogTitle", "imageErrorDialogMessage");
                            }
                        }
                    });
                    item.setFont(AlcConstants.FONT_MEDIUM);
                    menu.add(item);
                }
                if (files.length == 0) {
                    JMenuItem none = new JMenuItem("(no textures yet)");
                    none.setEnabled(false);
                    menu.add(none);
                }
                menu.addSeparator();
                JMenuItem add = new JMenuItem(new AbstractAction("Add Textures...") {

                    public void actionPerformed(ActionEvent ev) {
                        AlcFolders.addTextures(null);
                    }
                });
                add.setFont(AlcConstants.FONT_MEDIUM);
                menu.add(add);
                JMenuItem open = new JMenuItem(new AbstractAction("Open Textures Folder...") {

                    public void actionPerformed(ActionEvent ev) {
                        openFolder(folder());
                    }
                });
                open.setFont(AlcConstants.FONT_MEDIUM);
                menu.add(open);
            }

            public void menuDeselected(MenuEvent e) {
            }

            public void menuCanceled(MenuEvent e) {
            }
        });
        return menu;
    }
}
