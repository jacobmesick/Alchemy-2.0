/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 * 
 *  Copyright (c) 2007-2010 Karl D.D. Willis
 * 
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 * 
 *  Alchemy is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 * 
 *  You should have received a copy of the GNU General Public License
 *  along with Alchemy.  If not, see <http://www.gnu.org/licenses/>.
 * 
 */
package org.alchemy.core;

import java.awt.Insets;
import java.net.URL;
import javax.swing.*;

/** Custom toggle button to fit the subtoolbar */
public class AlcSubToggleButton extends JToggleButton implements AlcConstants {

    public AlcSubToggleButton(String text, URL iconUrl) {

        if (iconUrl != null) {
            // Set the main icon
            this.setIcon(AlcUtil.getImageIcon(iconUrl));
            // Set the rollover icon
            URL rolloverIconUrl = AlcUtil.appendStringToUrl(iconUrl, "-over");
            this.setRolloverIcon(AlcUtil.getImageIcon(rolloverIconUrl));
            // Set the selected icon
            URL selectedIconUrl = AlcUtil.appendStringToUrl(iconUrl, "-on");
            this.setSelectedIcon(AlcUtil.getImageIcon(selectedIconUrl));
            // Set the rollover - selected icon
            URL rolloverSelectedIconUrl = AlcUtil.appendStringToUrl(iconUrl, "-on-over");
            this.setRolloverSelectedIcon(AlcUtil.getImageIcon(rolloverSelectedIconUrl));
        }

        this.setFont(FONT_SMALL);
        this.setText(text);
        // Insets(int top, int left, int bottom, int right)
        this.setMargin(new Insets(0, 0, 0, 0));
        this.setIconTextGap(3);
        this.setBorderPainted(false);    // Draw the button shape
        this.setContentAreaFilled(false);  // Draw the background behind the button
        this.setFocusPainted(false);       // Draw the highlight when focused
    }

    /** Alchemy 2.0: text-only toggles get a purple pill when on, dimmed text when off */
    @Override
    protected void paintComponent(java.awt.Graphics g) {
        if (getIcon() == null) {
            java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            if (isSelected()) {
                g2.setColor(AlcTheme.ACCENT);
                g2.fillRoundRect(0, 1, getWidth(), getHeight() - 2, 8, 8);
                setForeground(java.awt.Color.WHITE);
            } else {
                if (getModel().isRollover()) {
                    g2.setColor(AlcTheme.pick(new java.awt.Color(0, 0, 0, 30), new java.awt.Color(255, 255, 255, 30)));
                    g2.fillRoundRect(0, 1, getWidth(), getHeight() - 2, 8, 8);
                }
                setForeground(AlcTheme.pick(new java.awt.Color(110, 110, 110), new java.awt.Color(150, 150, 160)));
            }
            g2.dispose();
        }
        super.paintComponent(g);
    }

    @Override
    public java.awt.Insets getInsets() {
        java.awt.Insets in = super.getInsets();
        if (getIcon() == null) {
            return new java.awt.Insets(in.top, in.left + 5, in.bottom, in.right + 5);
        }
        return in;
    }
}
