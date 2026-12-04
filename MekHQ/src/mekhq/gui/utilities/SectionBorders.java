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

package mekhq.gui.utilities;

import javax.swing.BorderFactory;
import javax.swing.border.Border;
import javax.swing.border.TitledBorder;

import megamek.client.ui.design.swing.TokenLafDefaults;
import megamek.client.ui.design.swing.TokenSections;

/**
 * Borders that title a group of fields. Under the MegaMek themes the title is a section header with its line, and the
 * content starts below it; other themes keep Swing's etched titled border.
 */
public final class SectionBorders {
    private static final int CLASSIC_PADDING = 5;

    private SectionBorders() {}

    /**
     * @param title the group's title
     *
     * @return a border titling a group, for the current theme
     */
    public static TitledBorder titled(String title) {
        return TokenLafDefaults.isActive() ? TokenSections.titled(title) : BorderFactory.createTitledBorder(title);
    }

    /**
     * @param title the group's title
     *
     * @return a border titling a group; other themes than the MegaMek ones also pad the content inside the frame
     */
    public static Border titledPadded(String title) {
        if (TokenLafDefaults.isActive()) {
            return TokenSections.titled(title);
        }
        return BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(title),
              BorderFactory.createEmptyBorder(CLASSIC_PADDING, CLASSIC_PADDING, CLASSIC_PADDING, CLASSIC_PADDING));
    }
}
