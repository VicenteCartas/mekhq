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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JButton;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import megamek.client.ui.design.swing.SpecialButton;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SpecialButtonSlotTest {
    private static final String MEGAMEK_DARK = "megamek.client.ui.design.swing.MegaMekDarkLaf";
    private static final String CLASSIC = "com.formdev.flatlaf.FlatDarculaLaf";
    private static final String ORACLE = "<html><center>Roleplay<br>Engine &amp;<br>Journal</center></html>";

    private LookAndFeel previous;

    @BeforeEach
    void rememberTheme() {
        previous = UIManager.getLookAndFeel();
    }

    @AfterEach
    void restoreTheme() throws Exception {
        if (previous != null) {
            UIManager.setLookAndFeel(previous);
        }
    }

    @Test
    void htmlBreaksBecomeStackedPlainLines() {
        assertEquals("Roleplay\nEngine &\nJournal", SpecialButtonSlot.stackedLines(ORACLE));
        assertEquals("GM Mode", SpecialButtonSlot.stackedLines("GM Mode"));
        assertEquals("", SpecialButtonSlot.stackedLines(null));
    }

    @Test
    void showsTheButtonForTheCurrentThemeAndFollowsSwitches() throws Exception {
        UIManager.setLookAndFeel(MEGAMEK_DARK);
        SpecialButtonSlot slot = new SpecialButtonSlot(ORACLE, "Oracle");
        JButton special = slot.shownButton();
        assertInstanceOf(SpecialButton.class, special);
        assertEquals("Roleplay\nEngine &\nJournal", special.getText());
        assertTrue(special.isVisible());

        UIManager.setLookAndFeel(CLASSIC);
        SwingUtilities.updateComponentTreeUI(slot);
        JButton classic = slot.shownButton();
        assertInstanceOf(RoundedJButton.class, classic);
        assertTrue(classic.isVisible());
        assertFalse(special.isVisible());
        assertTrue(classic.getFont().isBold());
    }

    @Test
    void listenersAndEnabledStateReachBothButtons() throws Exception {
        UIManager.setLookAndFeel(MEGAMEK_DARK);
        SpecialButtonSlot slot = new SpecialButtonSlot(ORACLE, "Oracle");
        AtomicInteger clicks = new AtomicInteger();
        slot.addActionListener(event -> clicks.incrementAndGet());
        JButton special = slot.shownButton();
        special.doClick();

        UIManager.setLookAndFeel(CLASSIC);
        JButton classic = slot.shownButton();
        classic.doClick();
        assertEquals(2, clicks.get());

        slot.setEnabled(false);
        assertFalse(special.isEnabled());
        assertFalse(classic.isEnabled());
    }
}
