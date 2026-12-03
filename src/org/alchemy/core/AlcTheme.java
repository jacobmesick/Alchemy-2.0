/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.net.URL;
import java.util.prefs.Preferences;
import javax.swing.ImageIcon;
import javax.swing.UIManager;
import javax.swing.plaf.ColorUIResource;

/**
 * Alchemy 2.0 look: a dark theme with a purple accent (in the spirit of
 * Resolume's dark UI) and a toolbar docked above the canvas that never hides.
 * Both are options in View, and take effect after a restart.
 */
public final class AlcTheme {

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/ui");
    private static final boolean DARK = PREFS.getBoolean("dark", true);
    private static final boolean DOCKED = PREFS.getBoolean("docked", true);

    // ---- palette
    /** Green accent, taken from the Alchemy logo */
    public static final Color ACCENT = new Color(53, 175, 45);
    public static final Color ACCENT_LIGHT = new Color(110, 225, 92);
    /** Slider fills: a deeper green so the value line stands out */
    public static final Color ACCENT_DEEP = new Color(40, 132, 34);
    /** Text drawn on top of the accent colour */
    public static final Color ON_ACCENT = new Color(14, 18, 14);
    // Neutral greys, a step lighter, like Resolume's panels
    static final Color TEXT = new Color(218, 218, 218);
    static final Color TEXT_DIM = new Color(158, 158, 158);
    static final Color BG = new Color(33, 33, 33);
    static final Color PANEL = new Color(46, 46, 46);
    static final Color PANEL_2 = new Color(58, 58, 58);
    static final Color LINE = new Color(72, 72, 72);
    static final Color FIELD = new Color(26, 26, 26);
    /** The brush settings bar: a dark, greyed version of the green (like Resolume's highlighted rows) */
    static final Color SUB_BAR = new Color(43, 72, 45);
    static final Color SUB_BAR_2 = new Color(37, 63, 39);

    // ---- font: Noto Sans (SIL Open Font License), close to Resolume's interface font
    private static String fontName;

    /** Alchemy's interface font at a size and style; Noto Sans when it loads, otherwise the system sans */
    static java.awt.Font font(int style, float size) {
        if (fontName == null) {
            fontName = "SansSerif";
            try {
                for (String f : new String[]{"NotoSans-Regular.ttf", "NotoSans-Bold.ttf"}) {
                    java.io.InputStream in = AlcTheme.class.getResourceAsStream("/org/alchemy/data/fonts/" + f);
                    if (in != null) {
                        java.awt.Font ft = java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, in);
                        in.close();
                        java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(ft);
                        fontName = ft.getFamily();
                    }
                }
            } catch (Exception ex) {
                fontName = "SansSerif";
            }
        }
        return new java.awt.Font(fontName, style, Math.round(size));
    }

    private AlcTheme() {
    }

    public static boolean isDark() {
        return DARK;
    }

    /** Toolbar docked above the canvas (always visible) */
    public static boolean isDocked() {
        return DOCKED && Alchemy.preferences != null && !Alchemy.preferences.paletteAttached
                && !Alchemy.preferences.simpleToolBar;
    }

    static boolean dockedPref() {
        return DOCKED;
    }

    static boolean darkPref() {
        return DARK;
    }

    static void setDarkPref(boolean on) {
        PREFS.putBoolean("dark", on);
    }

    static void setDockedPref(boolean on) {
        PREFS.putBoolean("docked", on);
    }

    /** Light colour for the classic theme, dark colour for the dark theme */
    static Color pick(Color light, Color dark) {
        return DARK ? dark : light;
    }

    /** Dark Nimbus look for windows, menus, dialogs and sliders. Returns false to keep the system look. */
    static boolean installLookAndFeel() {
        if (!DARK) {
            return false;
        }
        try {
            put("control", PANEL);
            put("info", PANEL_2);
            put("nimbusBase", new Color(26, 26, 30));
            put("nimbusAlertYellow", new Color(248, 187, 0));
            put("nimbusDisabledText", new Color(110, 110, 118));
            put("nimbusFocus", ACCENT);
            put("nimbusGreen", new Color(120, 190, 90));
            put("nimbusInfoBlue", ACCENT);
            put("nimbusLightBackground", FIELD);
            put("nimbusOrange", ACCENT);
            put("nimbusRed", new Color(220, 80, 80));
            put("nimbusSelectedText", Color.WHITE);
            put("nimbusSelectionBackground", ACCENT);
            put("nimbusSelection", ACCENT);
            put("text", TEXT);
            put("textForeground", TEXT);
            put("textHighlight", ACCENT);
            put("menu", PANEL);
            put("menuText", TEXT);
            put("ToolTip.background", PANEL_2);
            put("ToolTip.foreground", TEXT);
            UIManager.put("ToolTip.border", javax.swing.BorderFactory.createLineBorder(LINE));
            UIManager.put("defaultFont", new javax.swing.plaf.FontUIResource(font(java.awt.Font.PLAIN, 12)));
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    // after installing, a few keys need setting again on the defaults
                    UIManager.getLookAndFeelDefaults().put("ToolTip.background", new ColorUIResource(PANEL_2));
                    UIManager.getLookAndFeelDefaults().put("Menu[Enabled].textForeground", new ColorUIResource(TEXT));
                    UIManager.getLookAndFeelDefaults().put("MenuItem[Enabled].textForeground", new ColorUIResource(TEXT));
                    UIManager.getLookAndFeelDefaults().put("CheckBoxMenuItem[Enabled].textForeground", new ColorUIResource(TEXT));
                    UIManager.getLookAndFeelDefaults().put("RadioButtonMenuItem[Enabled].textForeground", new ColorUIResource(TEXT));
                    paintMenus(UIManager.getLookAndFeelDefaults());
                    // Nimbus pads buttons a lot; Alchemy's toolbar wants them snug
                    javax.swing.UIDefaults d = UIManager.getLookAndFeelDefaults();
                    d.put("defaultFont", new javax.swing.plaf.FontUIResource(font(java.awt.Font.PLAIN, 12)));
                    d.put("Button.contentMargins", new javax.swing.plaf.InsetsUIResource(2, 3, 2, 3));
                    d.put("ToggleButton.contentMargins", new javax.swing.plaf.InsetsUIResource(2, 3, 2, 3));
                    return true;
                }
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
        return false;
    }

    /** Flat dark menus with a green highlight (Nimbus paints these itself, ignoring setBackground) */
    private static void paintMenus(javax.swing.UIDefaults d) {
        javax.swing.Painter<javax.swing.JComponent> panel = fill(PANEL, null);
        javax.swing.Painter<javax.swing.JComponent> popup = fill(PANEL_2, LINE);
        javax.swing.Painter<javax.swing.JComponent> hover = fill(ACCENT_DEEP, null);
        d.put("MenuBar[Enabled].backgroundPainter", panel);
        d.put("MenuBar[Enabled].borderPainter", fill(PANEL, null));
        d.put("MenuBar:Menu[Selected].backgroundPainter", hover);
        d.put("PopupMenu[Enabled].backgroundPainter", popup);
        d.put("PopupMenu[Disabled].backgroundPainter", popup);
        d.put("PopupMenuSeparator[Enabled].backgroundPainter", fill(LINE, null));
        for (String item : new String[]{"MenuItem", "RadioButtonMenuItem", "CheckBoxMenuItem", "Menu"}) {
            d.put(item + "[MouseOver].backgroundPainter", hover);
            d.put(item + "[MouseOver+Selected].backgroundPainter", hover);
            if (item.equals("Menu")) {
                d.put(item + "[Enabled+Selected].backgroundPainter", hover);
            }
            d.put(item + "[MouseOver].textForeground", new ColorUIResource(Color.WHITE));
        }
        d.put("MenuBar:Menu[Enabled].textForeground", new ColorUIResource(TEXT));
        d.put("MenuBar:Menu[Selected].textForeground", new ColorUIResource(Color.WHITE));
    }

    private static javax.swing.Painter<javax.swing.JComponent> fill(final Color c, final Color border) {
        return new javax.swing.Painter<javax.swing.JComponent>() {

            public void paint(java.awt.Graphics2D g, javax.swing.JComponent object, int width, int height) {
                g.setColor(c);
                g.fillRect(0, 0, width, height);
                if (border != null) {
                    g.setColor(border);
                    g.drawRect(0, 0, width - 1, height - 1);
                }
            }
        };
    }

    private static void put(String key, Color c) {
        UIManager.put(key, new ColorUIResource(c));
    }

    // ------------------------------------------------------------ icons

    /**
     * Recolour a toolbar icon for the dark theme: the dark glyphs become light,
     * light fills become dark, and "on" / pressed versions turn purple.
     * Coloured artwork (logos, colour swatches) is left as it is.
     */
    static ImageIcon themeIcon(ImageIcon icon, URL url) {
        if (!DARK || icon == null || icon.getIconWidth() <= 0) {
            return icon;
        }
        String name = url == null ? "" : url.getPath().toLowerCase();
        if (name.contains("logo") || name.contains("color-") || name.contains("swatch") || name.contains("cursor")) {
            return icon;
        }
        boolean on = name.contains("-on.") || name.contains("-down.");
        boolean over = name.contains("-over.");
        int w = icon.getIconWidth(), h = icon.getIconHeight();
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.drawImage(icon.getImage(), 0, 0, null);
        g.dispose();
        float[] hsb = new float[3];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = img.getRGB(x, y);
                int a = p >>> 24;
                if (a == 0) {
                    continue;
                }
                int r = (p >> 16) & 255, gr = (p >> 8) & 255, b = p & 255;
                Color.RGBtoHSB(r, gr, b, hsb);
                if (hsb[1] > 0.25f) {
                    // Alchemy's green "on" highlights follow the accent colour; other colours stay
                    if (hsb[0] > 0.18f && hsb[0] < 0.48f) {
                        float[] acc = Color.RGBtoHSB(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), null);
                        int c = Color.HSBtoRGB(acc[0], Math.min(1f, hsb[1] * 0.9f + 0.1f), Math.min(1f, hsb[2] * 1.05f));
                        img.setRGB(x, y, (a << 24) | (c & 0xFFFFFF));
                    }
                    continue;
                }
                float v = hsb[2];
                int nr, ng, nb;
                if (on) {
                    // dark glyph -> accent purple, light fill -> dark panel
                    float t = 1 - v;
                    nr = mix(PANEL.getRed(), ACCENT_LIGHT.getRed(), t);
                    ng = mix(PANEL.getGreen(), ACCENT_LIGHT.getGreen(), t);
                    nb = mix(PANEL.getBlue(), ACCENT_LIGHT.getBlue(), t);
                } else {
                    // invert the grey: black glyph -> light grey, white fill -> dark grey
                    float nv = over ? 1f - 0.85f * v : 0.88f - 0.72f * v;
                    int c = Math.round(Math.max(0, Math.min(1, nv)) * 255);
                    nr = c;
                    ng = c;
                    nb = Math.min(255, c + 6);
                }
                img.setRGB(x, y, (a << 24) | (nr << 16) | (ng << 8) | nb);
            }
        }
        return new ImageIcon(img);
    }

    private static int mix(int a, int b, float t) {
        return Math.round(a + (b - a) * Math.max(0, Math.min(1, t)));
    }
}
