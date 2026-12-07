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

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.utils.FloatArray;

/**
 * Where every page of the new-campaign flow puts what they all have, so nothing moves between steps: the heading and
 * its line in the top left, under the back plate. The plate that goes on is the screen's, in the top right.
 */
final class SetupLayout {
    static final float MARGIN = 40;
    /** The heading's top and its line's top, below the stage's top. */
    private static final float HEADING_TOP = 92;
    private static final float SUBTITLE_TOP = 144;

    private SetupLayout() {
    }

    /** Puts {@code heading} and its {@code subtitle} in the top left of a page {@code height} tall. */
    static void heading(Label heading, Label subtitle, float height) {
        heading.pack();
        heading.setPosition(MARGIN, MathUtils.round(height - HEADING_TOP - heading.getHeight()));
        subtitle.pack();
        subtitle.setPosition(MARGIN, MathUtils.round(height - SUBTITLE_TOP - subtitle.getHeight()));
    }

    /** Adds the heading's box to {@code boxes}, for the map's names to keep out of. */
    static void keepOut(FloatArray boxes, Label heading, Label subtitle) {
        float pad = 10;
        boxes.addAll(MARGIN - pad, subtitle.getY() - pad, Math.max(heading.getRight(), subtitle.getRight()) + pad,
              heading.getTop() + pad);
    }

    /** Darkens the map behind the heading, at {@code alpha}, so it reads over the map's borders. */
    static void shade(SetupPaint paint, Batch batch, float alpha, Label heading) {
        paint.spot(batch, SetupColors.BASE, alpha * 0.85f, -300, heading.getTop() - 230, 1300, 320);
    }
}
