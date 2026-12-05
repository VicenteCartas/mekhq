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

import static mekhq.utilities.MHQInternationalization.getText;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiTheme;

/**
 * The plate in the new-campaign flow's top left corner that leaves it for the main menu, as Escape does: a dark
 * plate with corner ticks, a chevron, and the key that does the same.
 */
final class SetupBack extends Group {
    static final float WIDTH = 132;
    static final float HEIGHT = 56;
    /** The chevron's box; its glyph fills about half of it. */
    private static final int CHEVRON = 22;

    private final SetupPaint paint;
    private final Image chevron;
    private final Label name;
    private final Label key;
    private final ClickListener click;
    private float hover;

    SetupBack(UiKit ui, SetupPaint paint, Runnable back) {
        this.paint = paint;
        setSize(WIDTH, HEIGHT);
        setTouchable(Touchable.enabled);
        chevron = ui.icon("chevron-left", CHEVRON, UiTheme.TEXT);
        name = ui.label(getText("NewCampaign.back"), "hud-medium", 12, UiTheme.TEXT);
        key = ui.label(getText("NewCampaign.backKey"), "hud-medium", 11, SetupColors.SECOND);
        for (Actor actor : new Actor[] { chevron, name, key }) {
            actor.setTouchable(Touchable.disabled);
            addActor(actor);
        }
        click = new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                back.run();
            }
        };
        addListener(click);
        chevron.setSize(CHEVRON, CHEVRON);
        chevron.setPosition((WIDTH - CHEVRON) / 2, HEIGHT - 4 - CHEVRON);
        name.pack();
        name.setPosition((WIDTH - name.getWidth()) / 2, HEIGHT - 26 - name.getHeight() + 2);
        key.pack();
        key.setPosition((WIDTH - key.getWidth()) / 2, HEIGHT - 41 - key.getHeight() + 2);
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        float x = getX();
        float y = getY();
        paint.rect(batch, SetupColors.PLATE, parentAlpha, x, y, WIDTH, HEIGHT);
        paint.rect(batch, SetupColors.HOVER, parentAlpha * hover, x, y, WIDTH, HEIGHT);
        paint.ticks(batch, SetupColors.CONTROL, parentAlpha, x, y, WIDTH, HEIGHT, 8, 2);
        paint.ticks(batch, UiTheme.MINT, parentAlpha * hover, x, y, WIDTH, HEIGHT, 8, 2);
        chevron.setColor(SetupColors.mix(UiTheme.TEXT, UiTheme.MINT, hover));
        super.draw(batch, parentAlpha);
    }

    /** Puts the plate's top left corner at ({@code x}, {@code top}). */
    void place(float x, float top) {
        setPosition(MathUtils.round(x), MathUtils.round(top - HEIGHT));
    }
}
