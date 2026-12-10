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
package mekhq.gui.gdx.hub;

import com.badlogic.gdx.graphics.Color;
import megamek.client.ui.gdx.UiTheme;

/** The new-campaign flow's colors, from the design tokens where the tokens have them. */
final class SetupColors {
    /** The void the flow sits on, which the map's edges and the scrims fade into. */
    static final Color BASE = UiTheme.tokenColor("surface.base");
    /** A card's face: the panel surface, a little see-through, as its overlay token is. */
    static final Color PANEL = new Color(18 / 255f, 24 / 255f, 26 / 255f, 0.92f);
    /** The back plate's face, a shade over the panel. */
    static final Color PLATE = new Color(18 / 255f, 24 / 255f, 26 / 255f, 1);
    /** A faint lightening under the pointer. */
    static final Color HOVER = new Color(1, 1, 1, 0.05f);
    static final Color SECOND = UiTheme.tokenColor("text.secondary");
    static final Color MUTED = UiTheme.tokenColor("text.muted");
    static final Color DIM = UiTheme.tokenColor("text.disabled");
    static final Color CONTROL = UiTheme.tokenColor("border.control");
    static final Color SUBTLE = UiTheme.tokenColor("border.subtle");
    static final Color INVERSE = UiTheme.tokenColor("surface.inverse");
    static final Color DANGER = UiTheme.tokenColor("status.danger");
    /** A finished step's dot: the accent, dimmed. */
    static final Color DONE = new Color(70 / 255f, 120 / 255f, 110 / 255f, 1);
    /** The fill behind a tag on a card, the void nearly opaque. */
    static final Color TAG = new Color(14 / 255f, 19 / 255f, 20 / 255f, 0.86f);

    private static final Color MIXED = new Color();

    private SetupColors() {
    }

    /** {@code value} a frame's step of the way to {@code target}, settling in about a fifth of a second. */
    static float ease(float value, float target, float delta) {
        float next = value + (target - value) * (1 - (float) Math.exp(-delta * 14));
        return Math.abs(next - target) < 0.002f ? target : next;
    }

    /** {@code from} {@code amount} of the way to {@code to}, in a color shared until the next call. */
    static Color mix(Color from, Color to, float amount) {
        return MIXED.set(from).lerp(to, amount);
    }
}
