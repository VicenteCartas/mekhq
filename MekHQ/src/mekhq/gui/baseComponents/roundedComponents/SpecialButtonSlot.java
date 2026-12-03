/*
 * Copyright (C) 2026 The MegaMek Team. All Rights Reserved.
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

import java.awt.CardLayout;
import java.awt.Font;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

import megamek.client.ui.design.swing.SpecialButton;
import megamek.client.ui.design.swing.TokenButtons;

/**
 * A top-bar button that is a MegaMek design system special button under a MegaMek theme and a bold
 * {@link RoundedJButton} under a classic one. Both are built up front and the slot shows the one that matches the
 * current theme, switching when the look and feel changes, so a runtime theme switch needs no rebuild.
 *
 * <p>The label may be HTML with {@code <br>} line breaks, as the classic button has always used; the special button
 * gets the same lines as plain text.</p>
 */
public class SpecialButtonSlot extends JPanel {
    private static final String CLASSIC = "classic";
    private static final String SPECIAL = "special";

    private final RoundedJButton classic;
    private final SpecialButton special;

    public SpecialButtonSlot(String htmlText, String toolTip) {
        super(new CardLayout());
        setOpaque(false);
        classic = new RoundedJButton(htmlText);
        classic.setHorizontalAlignment(SwingConstants.CENTER);
        classic.setFont(classic.getFont().deriveFont(Font.BOLD));
        classic.setToolTipText(toolTip);
        special = TokenButtons.special(stackedLines(htmlText), TokenButtons.Size.REGULAR);
        special.setToolTipText(toolTip);
        add(classic, CLASSIC);
        add(special, SPECIAL);
        showForTheme();
    }

    public void addActionListener(ActionListener listener) {
        classic.addActionListener(listener);
        special.addActionListener(listener);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        classic.setEnabled(enabled);
        special.setEnabled(enabled);
    }

    /** The button the current theme shows. */
    public JButton shownButton() {
        return RoundedLineBorder.followsDesignSystem() ? special : classic;
    }

    @Override
    public void updateUI() {
        super.updateUI();
        // Called by the JPanel constructor too, before the buttons exist
        if (special != null) {
            showForTheme();
        }
    }

    private void showForTheme() {
        ((CardLayout) getLayout()).show(this, RoundedLineBorder.followsDesignSystem() ? SPECIAL : CLASSIC);
    }

    /**
     * Turns an HTML label into plain text with one {@code \n} per {@code <br>}, the form a special button stacks.
     *
     * @param htmlText the label, HTML or plain
     *
     * @return the label's lines as plain text, joined by {@code \n}
     */
    static String stackedLines(String htmlText) {
        if (htmlText == null) {
            return "";
        }
        List<String> lines = new ArrayList<>();
        for (String line : htmlText.split("(?i)<br\\s*/?>")) {
            String plain = RoundedLineBorder.plainText(line);
            if (!plain.isEmpty()) {
                lines.add(plain);
            }
        }
        return String.join("\n", lines);
    }
}
