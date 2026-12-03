/*
 * Copyright (C) 2025 The MegaMek Team. All Rights Reserved.
 *
 * This file is part of MekHQ.
 *
 * MekHQ is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License (GPL),
 * version 3 or (at your option) any later version,
 * as published by the Free Software Foundation.
 *
 * MekHQ is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty
 * of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * A copy of the GPL should have been included with this project;
 * if not, see <https://www.gnu.org/licenses/>.
 *
 * NOTICE: The MegaMek organization is a non-profit group of volunteers
 * creating free software for the BattleTech community.
 *
 * MechWarrior, BattleMech, `Mech and AeroTech are registered trademarks
 * of The Topps Company, Inc. All Rights Reserved.
 *
 * Catalyst Game Labs and the Catalyst Game Labs logo are trademarks of
 * InMediaRes Productions, LLC.
 *
 * MechWarrior Copyright Microsoft Corporation. MekHQ was created under
 * Microsoft's "Game Content Usage Rules"
 * <https://www.xbox.com/en-US/developers/rules> and it is not endorsed by or
 * affiliated with Microsoft.
 */
package mekhq.gui.baseComponents.roundedComponents;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.util.Locale;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import javax.swing.border.AbstractBorder;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;
import javax.swing.border.TitledBorder;

import megamek.client.ui.clientGUI.GUIPreferences;
import megamek.client.ui.design.swing.TokenFrameBorder;
import megamek.client.ui.design.swing.TokenPanel;
import megamek.client.ui.design.swing.TokenSections;
import megamek.client.ui.util.UIUtil;

/**
 * {@code RoundedLineBorder} is a custom border implementation for Swing components that draws a rectangular border with
 * rounded corners, a configurable color, thickness, and arc radius.
 *
 * <p>This border is suitable for modern UI designs that require rounded visual elements. It also provides a
 * convenience method to create a compound border with built-in padding.</p>
 *
 * @author Illiani
 * @since 0.50.07
 */
public class RoundedLineBorder extends AbstractBorder {
    private static final int PADDING = 5;
    private static final int SUBTLE_PADDING = 4;
    /** The space around a panel border's frame under a design system theme, in unscaled pixels. */
    private static final int PANEL_MARGIN = 3;
    private static final String TITLE_GAP = "  ";
    private static final String HTML_TITLE_GAP = "&nbsp;&nbsp;";
    private static final String HTML_CLOSE = "</html>";

    private final Color color;
    private final int thickness;
    private final int arc;
    /** Whether the color is the generic gray, which a design system theme swaps for its own line color. */
    private final boolean neutral;

    /**
     * Whether the current look and feel is a MegaMek design system theme. Rounded components then draw that theme's
     * shapes instead of their own.
     *
     * @return {@code true} under MegaMek Dark or MegaMek Light
     */
    public static boolean followsDesignSystem() {
        LookAndFeel lookAndFeel = UIManager.getLookAndFeel();
        return (lookAndFeel != null) && GUIPreferences.isMegaMekTheme(lookAndFeel.getClass().getName());
    }

    /**
     * Creates a {@link CompoundBorder} consisting of a {@code RoundedLineBorder} with default color, thickness, and
     * arc, combined with internal padding.
     *
     * @return a compound border with a rounded line border and padding.
     *
     * @author Illiani
     * @since 0.50.07
     */
    public static CompoundBorder createRoundedLineBorder() {
        Border rounded = new RoundedLineBorder(UIUtil.uiIndependentGray(), 2, 16);
        Border padding = BorderFactory.createEmptyBorder(PADDING, PADDING, PADDING, PADDING);

        return BorderFactory.createCompoundBorder(rounded, padding);
    }

    /**
     * Creates a compound border consisting of a rounded line border with a specified titled label.
     *
     * <p>The title is rendered as HTML to allow rich text formatting.</p>
     *
     * @param borderTitle the title to display on the border; HTML markup can be used.
     *
     * @return a {@link TitledBorder} with a rounded line and titled label.
     *
     * @author Illiani
     * @since 0.50.07
     */
    public static TitledBorder createRoundedLineBorder(String borderTitle) {
        return createRoundedTitledBorder(RoundedLineBorder.createRoundedLineBorder(),
              String.format("<html><b>%s</b></html>", borderTitle));
    }

    /** Creates a titled rounded border using the supplied visual details and internal padding. */
    public static TitledBorder createRoundedLineBorder(String borderTitle, Color color, int thickness, int arc,
          int padding) {
        Border rounded = new RoundedLineBorder(color, thickness, arc);
        Border innerPadding = BorderFactory.createEmptyBorder(padding, padding, padding, padding);

        return createRoundedTitledBorder(BorderFactory.createCompoundBorder(rounded, innerPadding), borderTitle);
    }

    /** Creates a compact 1px rounded border. */
    public static CompoundBorder createSubtleRoundedLineBorder() {
        Border rounded = new RoundedLineBorder(getSubtleBorderColor(), 1, 10, true);
        Border padding = BorderFactory.createEmptyBorder(SUBTLE_PADDING,
              SUBTLE_PADDING,
              SUBTLE_PADDING,
              SUBTLE_PADDING);

        return BorderFactory.createCompoundBorder(rounded, padding);
    }

    /** Creates a titled compact 1px rounded border. */
    public static TitledBorder createSubtleRoundedLineBorder(String borderTitle) {
        return createRoundedTitledBorder(RoundedLineBorder.createSubtleRoundedLineBorder(),
              String.format("<html><b>%s</b></html>", borderTitle));
    }

    private static TitledBorder createRoundedTitledBorder(Border border, String borderTitle) {
        return new RoundedTitledBorder(border, borderTitle);
    }

    /**
     * Creates the border of a panel that groups a whole area, such as a card in the campaign's top bar. Under a classic
     * theme it is {@link #createRoundedLineBorder(String)}, or no border without a title; under a MegaMek design system
     * theme it is the theme's panel frame, with its surface and corner ticks, and the title as a section header.
     *
     * <p>The frame paints the panel's surface over whatever the component paints itself, so use it only on
     * containers, and make the panels inside them transparent so the surface shows through.</p>
     *
     * @param borderTitle the title, which may be HTML, or {@code null} for none
     *
     * @return the border
     */
    public static TitledBorder createPanelBorder(String borderTitle) {
        if ((borderTitle == null) || borderTitle.isBlank()) {
            return new RoundedTitledBorder(null, null, true);
        }
        return new RoundedTitledBorder(createRoundedLineBorder(), String.format("<html><b>%s</b></html>",
              borderTitle), true);
    }

    private static String addTitleGap(String title) {
        if ((title == null) || title.isBlank()) {
            return title;
        }

        int htmlCloseIndex = title.toLowerCase(Locale.ROOT).lastIndexOf(HTML_CLOSE);
        if (htmlCloseIndex >= 0) {
            String htmlTitle = title.substring(0, htmlCloseIndex);
            if (htmlTitle.endsWith(HTML_TITLE_GAP)) {
                return title;
            }
            return htmlTitle + HTML_TITLE_GAP + title.substring(htmlCloseIndex);
        }

        return title.endsWith(TITLE_GAP) ? title : title + TITLE_GAP;
    }

    private static Color getSubtleBorderColor() {
        Color color = UIManager.getColor("Component.borderColor");
        if (color == null) {
            color = UIManager.getColor("Separator.foreground");
        }
        return (color == null) ? UIUtil.uiIndependentGray() : color;
    }

    /**
     * Constructs a new {@code RoundedLineBorder} with the specified color, thickness, and arc radius.
     *
     * @param color     the color of the border's lines
     * @param thickness the thickness of the border's lines in pixels
     * @param arc       the arc (corner radius) of the border in pixels
     *
     * @author Illiani
     * @since 0.50.07
     */
    public RoundedLineBorder(final Color color, final int thickness, final int arc) {
        this(color, thickness, arc, UIUtil.uiIndependentGray().equals(color));
    }

    private RoundedLineBorder(final Color color, final int thickness, final int arc, final boolean neutral) {
        this.color = color;
        this.thickness = thickness;
        this.arc = arc;
        this.neutral = neutral;
    }

    /**
     * A titled border that keeps its classic look under a classic theme. Under a MegaMek design system theme it draws
     * that theme's shapes instead: its line (or, for a panel border, the ticked panel frame) around the whole
     * component, and the title as a section header inside it, so the theme can change at any time.
     */
    private static class RoundedTitledBorder extends TitledBorder {
        private final boolean panel;
        private final boolean classicNone;
        private Border panelFrame;
        private TitledBorder header;
        private String headerSource;

        private RoundedTitledBorder(Border border, String title) {
            this(border, title, false);
        }

        /** Under a classic theme, a panel border made with a null {@code border} draws nothing and takes no room. */
        private RoundedTitledBorder(Border border, String title, boolean panel) {
            super(border);
            this.panel = panel;
            classicNone = border == null;
            setTitle(title);
        }

        @Override
        public void setTitle(String title) {
            super.setTitle(addTitleGap(title));
        }

        @Override
        public void paintBorder(Component component, Graphics graphics, int x, int y, int width, int height) {
            if (!followsDesignSystem()) {
                if (!classicNone) {
                    super.paintBorder(component, graphics, x, y, width, height);
                }
                return;
            }
            Border edge = edge();
            int margin = margin();
            edge.paintBorder(component, graphics, x + margin, y + margin, width - 2 * margin, height - 2 * margin);
            TitledBorder sectionHeader = header();
            if (sectionHeader != null) {
                Insets edgeInsets = edge.getBorderInsets(component);
                int headerY = y + margin + headerOffset(edgeInsets);
                sectionHeader.paintBorder(component, graphics, x + margin + edgeInsets.left, headerY,
                      width - 2 * margin - edgeInsets.left - edgeInsets.right, height - headerY + y);
            }
        }

        @Override
        public Insets getBorderInsets(Component component, Insets insets) {
            if (!followsDesignSystem()) {
                if (classicNone) {
                    insets.set(0, 0, 0, 0);
                    return insets;
                }
                return super.getBorderInsets(component, insets);
            }
            Insets edgeInsets = edge().getBorderInsets(component);
            int margin = margin();
            TitledBorder sectionHeader = header();
            int top = (sectionHeader == null) ? edgeInsets.top
                  : headerOffset(edgeInsets) + sectionHeader.getBorderInsets(component).top;
            insets.set(margin + top, margin + edgeInsets.left, margin + edgeInsets.bottom,
                  margin + edgeInsets.right);
            return insets;
        }

        @Override
        public Dimension getMinimumSize(Component component) {
            if (!followsDesignSystem()) {
                return super.getMinimumSize(component);
            }
            Insets insets = getBorderInsets(component);
            TitledBorder sectionHeader = header();
            int headerWidth = (sectionHeader == null) ? 0 : sectionHeader.getMinimumSize(component).width;
            return new Dimension(insets.left + insets.right + headerWidth, insets.top + insets.bottom);
        }

        @Override
        public int getBaseline(Component component, int width, int height) {
            return followsDesignSystem() ? -1 : super.getBaseline(component, width, height);
        }

        @Override
        public boolean isBorderOpaque() {
            return false;
        }

        /** The space around a panel's frame, so side by side panels keep apart; a section line has none. */
        private int margin() {
            return panel ? UIUtil.scaleForGUI(PANEL_MARGIN) : 0;
        }

        /**
         * How far below the edge's top the header starts. A panel's header sits in its padding, since the header has
         * room above its title already.
         */
        private int headerOffset(Insets edgeInsets) {
            return panel ? edgeInsets.top / 3 : edgeInsets.top;
        }

        /** The line around the component under a design system theme: the panel frame, or the wrapped border's. */
        private Border edge() {
            if (!panel) {
                return getBorder();
            }
            if (panelFrame == null) {
                panelFrame = TokenFrameBorder.panel(TokenPanel.Padding.REGULAR);
            }
            return panelFrame;
        }

        /** The section header for the title as plain text, or {@code null} when there is no title. */
        private TitledBorder header() {
            String title = getTitle();
            if (!Objects.equals(title, headerSource)) {
                headerSource = title;
                String plainTitle = plainText(title);
                header = plainTitle.isEmpty() ? null : TokenSections.titled(plainTitle);
            }
            if (header != null) {
                // The field, not the getter, which falls back to the theme's color
                header.setTitleColor(titleColor);
            }
            return header;
        }
    }

    /**
     * The text of an HTML title as plain text, since the design system's section header draws its title itself.
     *
     * @param title the title, which may be HTML
     *
     * @return the visible text, trimmed, or an empty string for no title
     */
    static String plainText(String title) {
        if (title == null) {
            return "";
        }
        String text = title.replaceAll("(?i)<br\\s*/?>", " ").replaceAll("<[^>]*>", "");
        text = text.replace("&nbsp;", " ")
                     .replace("&lt;", "<")
                     .replace("&gt;", ">")
                     .replace("&quot;", "\"")
                     .replace("&#39;", "'")
                     .replace("&apos;", "'")
                     .replace("&amp;", "&");
        return text.replaceAll("\\s+", " ").trim();
    }

    /**
     * Paints the border for the specified component with rounded corners. Under a MegaMek design system theme the
     * border takes that theme's corner radius and line width, and a neutral gray border takes its subtle line color;
     * a border colored for a reason keeps its color.
     *
     * @param component the component for which this border is being painted
     * @param graphics  the graphics context for painting
     * @param xPosition the x position of the painted border
     * @param yPosition the y position of the painted border
     * @param width     the width of the painted border
     * @param height    the height of the painted border
     *
     * @author Illiani
     * @since 0.50.07
     */
    @Override
    public void paintBorder(Component component, Graphics graphics, int xPosition, int yPosition, int width,
          int height) {
        Graphics2D graphics2D = (Graphics2D) graphics.create();
        graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        if (followsDesignSystem()) {
            Color themeLine = UIManager.getColor("Separator.foreground");
            float lineWidth = UIUtil.scaleForGUI((float) Math.max(1, UIManager.getInt("Component.borderWidth")));
            float lineArc = UIUtil.scaleForGUI((float) UIManager.getInt("Component.arc"));
            float half = lineWidth / 2;
            graphics2D.setColor((neutral && (themeLine != null)) ? themeLine : color);
            graphics2D.setStroke(new BasicStroke(lineWidth));
            graphics2D.draw(new RoundRectangle2D.Float(xPosition + half, yPosition + half, width - lineWidth,
                  height - lineWidth, lineArc, lineArc));
        } else {
            graphics2D.setColor(color);
            graphics2D.setStroke(new BasicStroke(thickness));
            int drawX = xPosition + thickness / 2;
            int drawY = yPosition + thickness / 2;
            int drawWidth = width - thickness;
            int drawHeight = height - thickness;
            graphics2D.drawRoundRect(drawX, drawY, drawWidth, drawHeight, arc, arc);
        }

        graphics2D.dispose();
    }
}
