/*
 * Copyright (C) 2025-2026 The MegaMek Team. All Rights Reserved.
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

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.border.Border;
import javax.swing.plaf.UIResource;

import megamek.client.ui.util.UIUtil;

/**
 * {@link RoundedJButton} is a custom {@link JButton} implementation that renders a button with rounded corners and a
 * customizable border. It sets up its look and feel to complement modern UI design standards and supports custom text,
 * background highlighting on hover and press, and smooth antialiased drawing.
 *
 * <p>Under a MegaMek design system theme it paints nothing of its own and looks like every other button of that
 * theme. It checks the theme again whenever the look and feel changes.</p>
 *
 * @author Illiani
 * @since 0.50.07
 */
public class RoundedJButton extends JButton {
    /**
     * The padding between the button border and its contents, in pixels.
     */
    protected static final int VERTICAL_PADDING = 5;
    protected static final int HORIZONTAL_PADDING = 5;

    /**
     * The thickness of the border, in pixels.
     */
    protected static final int THICKNESS = 2;

    /**
     * The arc diameter for the button's rounded corners, in pixels.
     */
    protected static final int ARC = 16;

    // Set from updateUI(), which JButton's constructor calls, so these fields have no initializers
    private boolean designSystem;
    private Border roundedBorder;

    /**
     * Constructs a default {@link RoundedJButton} with no text.
     *
     * @author Illiani
     * @since 0.50.07
     */
    public RoundedJButton() {
        super();
    }

    /**
     * Constructs a {@link RoundedJButton} with the specified text label.
     *
     * @param text the text label for the button
     *
     * @author Illiani
     * @since 0.50.07
     */
    public RoundedJButton(final String text) {
        super(text);
    }

    @Override
    public void updateUI() {
        designSystem = RoundedLineBorder.followsDesignSystem();
        if (designSystem && ownsBorder()) {
            // Lets the theme install its own button border
            setBorder(null);
        }
        prepareForTheme(designSystem);
        super.updateUI();
        applyThemeLook(designSystem);
    }

    /**
     * Called before the look and feel installs its defaults, so a subclass can hand back colors and fonts it set.
     *
     * @param designSystem whether the new theme is a MegaMek design system theme
     */
    protected void prepareForTheme(boolean designSystem) {
    }

    /**
     * Called after the look and feel installed its defaults. Under a classic theme the button fills its own rounded
     * face and draws the rounded frame from {@link #createFrame()}; under a design system theme the theme does both.
     *
     * @param designSystem whether the current theme is a MegaMek design system theme
     */
    protected void applyThemeLook(boolean designSystem) {
        setContentAreaFilled(designSystem);
        setFocusPainted(designSystem);
        if (!designSystem && ownsBorder()) {
            Border paddingBorder = BorderFactory.createEmptyBorder(VERTICAL_PADDING,
                  HORIZONTAL_PADDING,
                  VERTICAL_PADDING,
                  HORIZONTAL_PADDING);
            roundedBorder = BorderFactory.createCompoundBorder(createFrame(), paddingBorder);
            setBorder(roundedBorder);
        }
    }

    /**
     * @return the rounded frame drawn around the button under a classic theme
     */
    protected Border createFrame() {
        return new RoundedButtonBorder();
    }

    /**
     * @return {@code true} while the button follows a MegaMek design system theme
     */
    protected boolean isDesignSystemLook() {
        return designSystem;
    }

    /** Whether the current border is the theme's or this class's, rather than one a caller set. */
    private boolean ownsBorder() {
        Border border = getBorder();
        return (border == null) || (border instanceof UIResource) || (border == roundedBorder);
    }

    /**
     * Paints the component with rounded corners and background color depending on the button state (normal, pressed,
     * rollover, or disabled). Under a design system theme the theme paints the face instead.
     *
     * <p>Uses antialiasing for smooth rendering.</p>
     *
     * @param graphics the {@link Graphics} context in which to paint
     *
     * @author Illiani
     * @since 0.50.07
     */
    @Override
    protected void paintComponent(Graphics graphics) {
        if (designSystem) {
            super.paintComponent(graphics);
            return;
        }

        Graphics2D graphics2D = (Graphics2D) graphics.create();

        graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        if (getModel().isPressed()) {
            graphics2D.setColor(getBackground().darker());
        } else if (getModel().isRollover()) {
            graphics2D.setColor(getBackground().brighter());
        } else if (!getModel().isEnabled()) {
            graphics2D.setColor(getBackground().darker());
        } else {
            graphics2D.setColor(getBackground());
        }

        int width = getWidth();
        int height = getHeight();
        graphics2D.fillRoundRect(0, 0, width, height, ARC, ARC);

        graphics2D.dispose();
        super.paintComponent(graphics);
    }

    /**
     * {@link RoundedButtonBorder} is a subclass of {@link RoundedLineBorder} that defines a border with a specific
     * color, thickness, and corner arc.
     *
     * <p>Intended to be used as the border for {@link RoundedJButton}.</p>
     *
     * @author Illiani
     * @since 0.50.07
     */
    public static class RoundedButtonBorder extends RoundedLineBorder {
        /**
         * Constructs a new {@link RoundedButtonBorder} with predefined color, thickness, and corner arc.
         *
         * @author Illiani
         * @since 0.50.07
         */
        public RoundedButtonBorder() {
            super(UIUtil.uiIndependentGray(), THICKNESS, ARC);
        }
    }
}
