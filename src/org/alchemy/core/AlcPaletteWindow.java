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

import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.*;

/**
 * Alchemy 2.0: a colour palette window that lives inside the program.
 * <ul>
 * <li>Click a colour to draw with it; Shift-click sets the background</li>
 * <li>Right-click a colour to change, set as background, or remove it</li>
 * <li>Drag a colour onto another to reorder</li>
 * <li>Palettes are named and saved automatically; Save As makes a copy</li>
 * </ul>
 * Palettes are kept in Java preferences (org/alchemy/palettes), so they are
 * there every time Alchemy starts.
 */
class AlcPaletteWindow extends JDialog {

    private static AlcPaletteWindow instance;
    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/palettes");
    private static final String DEFAULT_NAME = "Alchemy Default";
    /** A palette for live visuals: neons, warm and cool ramps, greys */
    private static final String DEFAULT_COLOURS =
            "#ffffff,#d9d9d9,#a6a6a6,#737373,#404040,#000000,"
            + "#ff004d,#ff2a6d,#ff6b00,#ffb000,#ffe600,#c6ff00,"
            + "#35af2d,#00e676,#00ffc6,#00e5ff,#00a2ff,#2962ff,"
            + "#6a00ff,#a100ff,#d500f9,#ff00c8,#ff4fa3,#ff8a80,"
            + "#7a0019,#8c2d00,#7a5c00,#1b5e20,#004d61,#1a237e";
    private static final int CHIP = 30, COLS = 6;

    private final List<Color> colours = new ArrayList<Color>();
    private String name;
    private final JComboBox<String> chooser = new JComboBox<String>();
    private final JPanel grid = new JPanel(new GridLayout(0, COLS, 4, 4));
    private boolean loading;
    private int dragFrom = -1;

    static void open() {
        if (instance == null) {
            instance = new AlcPaletteWindow();
        }
        instance.setVisible(true);
        instance.toFront();
    }

    private AlcPaletteWindow() {
        super(Alchemy.window, "Colour Palette", false);
        setDefaultCloseOperation(HIDE_ON_CLOSE);
        if (PREFS.get(DEFAULT_NAME, null) == null) {
            PREFS.put(DEFAULT_NAME, DEFAULT_COLOURS);
        }
        JPanel root = new JPanel(new BorderLayout(6, 6));
        root.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        // Top: which palette, and the palette actions
        JPanel top = new JPanel(new BorderLayout(4, 0));
        top.add(chooser, BorderLayout.CENTER);
        JButton more = new JButton("...");
        more.setToolTipText("New, Save As, Rename, Delete, Reset");
        more.setMargin(new Insets(2, 8, 2, 8));
        more.setPreferredSize(new Dimension(40, chooser.getPreferredSize().height));
        final JPopupMenu menu = new JPopupMenu();
        menu.add(item("New empty palette", new Runnable() {

            public void run() {
                String n = ask("Name for the new palette", "My Palette");
                if (n != null) {
                    colours.clear();
                    saveAs(n);
                }
            }
        }));
        menu.add(item("Save As...", new Runnable() {

            public void run() {
                String n = ask("Save this palette as", name + " copy");
                if (n != null) {
                    saveAs(n);
                }
            }
        }));
        menu.add(item("Rename...", new Runnable() {

            public void run() {
                String n = ask("Rename palette", name);
                if (n != null && !n.equals(name)) {
                    String old = name;
                    saveAs(n);
                    PREFS.remove(old);
                    flush();
                    refreshChooser();
                }
            }
        }));
        menu.add(item("Delete this palette", new Runnable() {

            public void run() {
                if (names().size() <= 1) {
                    return;
                }
                if (JOptionPane.showConfirmDialog(AlcPaletteWindow.this, "Delete \"" + name + "\"? This can't be undone.",
                        "Delete palette", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                    PREFS.remove(name);
                    flush();
                    load(names().get(0));
                }
            }
        }));
        menu.addSeparator();
        menu.add(item("Reset \"" + DEFAULT_NAME + "\"", new Runnable() {

            public void run() {
                PREFS.put(DEFAULT_NAME, DEFAULT_COLOURS);
                flush();
                load(DEFAULT_NAME);
            }
        }));
        more.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Component c = (Component) e.getSource();
                menu.show(c, 0, c.getHeight());
            }
        });
        top.add(more, BorderLayout.EAST);
        root.add(top, BorderLayout.NORTH);

        // Middle: the colours
        grid.setOpaque(false);
        JScrollPane scroll = new JScrollPane(grid, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setPreferredSize(new Dimension(COLS * (CHIP + 4) + 16, 6 * (CHIP + 4)));
        root.add(scroll, BorderLayout.CENTER);

        // Bottom: add / send to the colour bar
        JPanel bottom = new JPanel(new GridLayout(1, 2, 4, 0));
        JButton add = new JButton("+ Add current");
        add.setToolTipText("Add the colour you are drawing with to this palette");
        add.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Color c = Alchemy.canvas.getColor();
                colours.add(new Color(c.getRed(), c.getGreen(), c.getBlue()));
                changed();
            }
        });
        JButton toBar = new JButton("Use in colour bar");
        toBar.setToolTipText("Put this palette into the swatch strip in the bottom colour bar");
        toBar.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.canvas.swatch.clear();
                Alchemy.canvas.swatch.addAll(colours);
                Alchemy.canvas.activeSwatchIndex = colours.isEmpty() ? -1 : 0;
                Alchemy.toolBar.refreshSwatch();
            }
        });
        bottom.add(add);
        bottom.add(toBar);
        JLabel hint = new JLabel("Click: draw colour   Shift-click: background   Right-click: edit   Drag: reorder");
        hint.setFont(hint.getFont().deriveFont(10f));
        hint.setForeground(AlcTheme.pick(Color.DARK_GRAY, AlcTheme.TEXT_DIM));
        JPanel south = new JPanel(new BorderLayout(0, 4));
        south.add(bottom, BorderLayout.NORTH);
        south.add(hint, BorderLayout.SOUTH);
        root.add(south, BorderLayout.SOUTH);

        chooser.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!loading && chooser.getSelectedItem() != null) {
                    load((String) chooser.getSelectedItem());
                }
            }
        });

        setContentPane(root);
        load(PREFS.get("~current", DEFAULT_NAME));
        pack();
        // beside the main window's right edge, if there is room
        Rectangle w = Alchemy.window.getBounds();
        setLocation(Math.max(0, w.x + w.width - getWidth() - 20), w.y + 140);
    }

    private JMenuItem item(String text, final Runnable r) {
        JMenuItem i = new JMenuItem(text);
        i.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        });
        return i;
    }

    private String ask(String question, String initial) {
        Object o = JOptionPane.showInputDialog(this, question, "Colour Palette", JOptionPane.PLAIN_MESSAGE, null, null, initial);
        if (o == null) {
            return null;
        }
        String n = o.toString().trim().replace(',', ' ');
        if (n.isEmpty() || n.startsWith("~")) {
            return null;
        }
        return n;
    }

    // ------------------------------------------------------------ storage

    private static List<String> names() {
        List<String> out = new ArrayList<String>();
        try {
            for (String k : PREFS.keys()) {
                if (!k.startsWith("~")) {
                    out.add(k);
                }
            }
        } catch (Exception ex) {
        }
        java.util.Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    private void load(String n) {
        String data = PREFS.get(n, null);
        if (data == null) {
            n = DEFAULT_NAME;
            data = PREFS.get(n, DEFAULT_COLOURS);
        }
        name = n;
        colours.clear();
        for (String hex : data.split(",")) {
            hex = hex.trim();
            if (hex.startsWith("#") && hex.length() == 7) {
                try {
                    colours.add(new Color(Integer.parseInt(hex.substring(1), 16)));
                } catch (NumberFormatException ex) {
                }
            }
        }
        PREFS.put("~current", name);
        flush();
        refreshChooser();
        rebuild();
    }

    private void saveAs(String n) {
        name = n;
        changed();
        refreshChooser();
    }

    /** Save straight away - every edit is kept */
    private void changed() {
        StringBuilder b = new StringBuilder();
        for (Color c : colours) {
            if (b.length() > 0) {
                b.append(',');
            }
            b.append(String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue()));
        }
        PREFS.put(name, b.toString());
        PREFS.put("~current", name);
        flush();
        rebuild();
    }

    private static void flush() {
        try {
            PREFS.flush();
        } catch (Exception ex) {
        }
    }

    private void refreshChooser() {
        loading = true;
        chooser.removeAllItems();
        for (String n : names()) {
            chooser.addItem(n);
        }
        chooser.setSelectedItem(name);
        loading = false;
    }

    // ------------------------------------------------------------ chips

    private void rebuild() {
        grid.removeAll();
        for (int i = 0; i < colours.size(); i++) {
            grid.add(chip(i));
        }
        grid.revalidate();
        grid.repaint();
    }

    private JComponent chip(final int index) {
        final Color c = colours.get(index);
        final JComponent chip = new JComponent() {

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g;
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(c);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 6, 6);
                Color cur = Alchemy.canvas.getColor();
                boolean current = cur.getRed() == c.getRed() && cur.getGreen() == c.getGreen() && cur.getBlue() == c.getBlue();
                g2.setColor(current ? AlcTheme.ACCENT_LIGHT : AlcTheme.pick(new Color(130, 130, 130), new Color(90, 90, 90)));
                g2.setStroke(new BasicStroke(current ? 2.5f : 1f));
                g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 6, 6);
            }
        };
        chip.setPreferredSize(new Dimension(CHIP, CHIP));
        chip.setToolTipText(String.format("#%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue()));
        chip.addMouseListener(new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) {
                    edit(index, chip, e.getX(), e.getY());
                    return;
                }
                dragFrom = index;
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    return;
                }
                Point p = SwingUtilities.convertPoint(chip, e.getPoint(), grid);
                Component over = grid.getComponentAt(p);
                int to = -1;
                for (int i = 0; i < grid.getComponentCount(); i++) {
                    if (grid.getComponent(i) == over) {
                        to = i;
                    }
                }
                if (dragFrom >= 0 && to >= 0 && to != dragFrom) {
                    Color moved = colours.remove(dragFrom);
                    colours.add(to, moved);
                    dragFrom = -1;
                    changed();
                    return;
                }
                dragFrom = -1;
                if (chip.contains(e.getPoint())) {
                    if (e.isShiftDown()) {
                        Alchemy.canvas.setBackgroundColor(c);
                    } else {
                        Alchemy.canvas.setColor(c);
                        Alchemy.toolBar.refreshColorButton();
                    }
                    grid.repaint();
                }
            }
        });
        return chip;
    }

    private void edit(final int index, Component on, int x, int y) {
        JPopupMenu m = new JPopupMenu();
        m.add(item("Change colour...", new Runnable() {

            public void run() {
                Color n = JColorChooser.showDialog(AlcPaletteWindow.this, "Palette colour", colours.get(index));
                if (n != null) {
                    colours.set(index, new Color(n.getRed(), n.getGreen(), n.getBlue()));
                    changed();
                }
            }
        }));
        m.add(item("Replace with current colour", new Runnable() {

            public void run() {
                Color c = Alchemy.canvas.getColor();
                colours.set(index, new Color(c.getRed(), c.getGreen(), c.getBlue()));
                changed();
            }
        }));
        m.add(item("Set as background", new Runnable() {

            public void run() {
                Alchemy.canvas.setBackgroundColor(colours.get(index));
            }
        }));
        m.addSeparator();
        m.add(item("Remove", new Runnable() {

            public void run() {
                colours.remove(index);
                changed();
            }
        }));
        m.show(on, x, y);
    }
}
