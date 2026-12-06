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
import megamek.client.ui.gdx.UiButton;

/**
 * Where every page of the new-campaign flow puts what they all have, so nothing moves between steps: the heading and
 * its line in the top left, and the button that goes on in the right, at the same height, above whatever the page
 * holds along the bottom.
 */
final class SetupLayout {
    static final float MARGIN = 40;
    /** The heading's top and its line's top, below the stage's top. */
    private static final float HEADING_TOP = 92;
    private static final float SUBTITLE_TOP = 144;
    /** The button's bottom above the stage's, its height and the narrowest it gets. */
    static final float ACTION_BOTTOM = 374;
    private static final float ACTION_HEIGHT = 48;
    private static final float ACTION_WIDTH = 308;
    /** From the button's bottom to the status under it. */
    private static final float STATUS_GAP = 14;

    private SetupLayout() {
    }

    /** Puts {@code heading} and its {@code subtitle} in the top left of a page {@code height} tall. */
    static void heading(Label heading, Label subtitle, float height) {
        heading.pack();
        heading.setPosition(MARGIN, MathUtils.round(height - HEADING_TOP - heading.getHeight()));
        subtitle.pack();
        subtitle.setPosition(MARGIN, MathUtils.round(height - SUBTITLE_TOP - subtitle.getHeight()));
    }

    /** Puts the page's {@code button} in the right of a page {@code width} wide, and its {@code status} under it. */
    static void action(UiButton button, Label status, float width) {
        button.pack();
        float buttonWidth = Math.max(ACTION_WIDTH, button.getPrefWidth() + 48);
        button.setSize(buttonWidth, ACTION_HEIGHT);
        button.setPosition(width - MARGIN - buttonWidth, ACTION_BOTTOM);
        status.pack();
        status.setWidth(buttonWidth);
        status.setPosition(button.getX(), MathUtils.round(ACTION_BOTTOM - STATUS_GAP - status.getHeight()));
    }

    /** Adds the heading's and the button's boxes to {@code boxes}, for the map's names to keep out of. */
    static void keepOut(FloatArray boxes, Label heading, Label subtitle, UiButton button, Label status) {
        float pad = 10;
        boxes.addAll(MARGIN - pad, subtitle.getY() - pad, Math.max(heading.getRight(), subtitle.getRight()) + pad,
              heading.getTop() + pad);
        float bottom = status.getText().length() == 0 ? button.getY() : status.getY();
        boxes.addAll(button.getX() - pad, bottom - pad, button.getRight() + pad, button.getTop() + pad);
    }

    /** Darkens the map behind the heading and the button, at {@code alpha}, so they read over its borders. */
    static void shade(SetupPaint paint, Batch batch, float alpha, Label heading, UiButton button) {
        paint.spot(batch, SetupColors.BASE, alpha * 0.85f, -300, heading.getTop() - 230, 1300, 320);
        paint.spot(batch, SetupColors.BASE, alpha * 0.8f, button.getX() - 140, button.getY() - 90,
              button.getWidth() + 280, button.getHeight() + 160);
    }
}
