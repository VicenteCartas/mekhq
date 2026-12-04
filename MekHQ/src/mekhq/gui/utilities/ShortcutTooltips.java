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

import java.util.Locale;
import java.util.regex.Pattern;
import javax.swing.JComponent;
import javax.swing.KeyStroke;

import megamek.client.ui.design.swing.TokenLafDefaults;
import megamek.client.ui.design.swing.TokenTooltips;

/**
 * Tooltips that show a control's keyboard shortcut in a key chip under a MegaMek theme. Under a classic theme the
 * control keeps its tooltip text as written, including any shortcut hint in it.
 */
public final class ShortcutTooltips {
    /** A shortcut hint written at the end of a tooltip, such as " (Ctrl+P)", which the key chip replaces. */
    private static final Pattern TRAILING_HINT = Pattern.compile("\\s*\\([^()]*\\)\\s*$");

    private ShortcutTooltips() {
    }

    /**
     * Gives {@code component} the tooltip {@code text}; under a MegaMek theme the tooltip shows {@code key} in a chip
     * beside the text, with any {@code <html>} wrapper and trailing shortcut hint taken off.
     */
    public static <T extends JComponent> T withKey(T component, String text, KeyStroke key) {
        String cardText = cardText(text);
        if (!TokenLafDefaults.isActive() || (cardText == null)) {
            component.setToolTipText(text);
            return component;
        }
        return TokenTooltips.withKey(component, cardText, key);
    }

    /**
     * The plain text a key chip card shows for {@code text}: without an {@code <html>} wrapper or a trailing
     * parenthesized shortcut hint. Null when the text has other markup, which a card can't show.
     */
    static String cardText(String text) {
        if (text == null) {
            return null;
        }
        String plain = text.strip();
        if (plain.toLowerCase(Locale.ROOT).startsWith("<html>")) {
            plain = plain.substring("<html>".length());
        }
        if (plain.toLowerCase(Locale.ROOT).endsWith("</html>")) {
            plain = plain.substring(0, plain.length() - "</html>".length());
        }
        if (plain.contains("<")) {
            return null;
        }
        plain = TRAILING_HINT.matcher(plain).replaceFirst("").strip();
        return plain.isEmpty() ? null : plain;
    }
}
