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
 * The plate in the new-campaign flow's top left corner that goes back a step, or on the first leaves the flow for the
 * main menu, as Escape does: a dark plate with corner ticks holding a chevron and where it goes, as tall as the step
 * strip's names and choices beside it.
 */
final class SetupBack extends Group {
    static final float HEIGHT = 44;
    /** The chevron's box; its glyph fills about half of it. */
    private static final int CHEVRON = 22;
    /** The room left of the chevron's box, between it and the name, and right of the name. */
    private static final float LEFT = 4;
    private static final float SPACE = 2;
    private static final float RIGHT = 14;

    private final SetupPaint paint;
    private final Image chevron;
    private final Label name;
    private final ClickListener click;
    private float hover;

    SetupBack(UiKit ui, SetupPaint paint, Runnable back) {
        this.paint = paint;
        setTouchable(Touchable.enabled);
        chevron = ui.icon("chevron-left", CHEVRON, UiTheme.TEXT);
        name = ui.label(getText("NewCampaign.back"), "hud-medium", 12, UiTheme.TEXT);
        for (Actor actor : new Actor[] { chevron, name }) {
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
        chevron.setPosition(LEFT, (HEIGHT - CHEVRON) / 2);
        label(name.getText().toString());
    }

    /** Names where the plate goes back to, and fits the plate to it. */
    void label(String text) {
        name.setText(text);
        name.pack();
        name.setPosition(LEFT + CHEVRON + SPACE, MathUtils.round((HEIGHT - name.getHeight()) / 2));
        setSize(MathUtils.round(name.getX() + name.getWidth() + RIGHT), HEIGHT);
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
        float width = getWidth();
        paint.rect(batch, SetupColors.PLATE, parentAlpha, x, y, width, HEIGHT);
        paint.rect(batch, SetupColors.HOVER, parentAlpha * hover, x, y, width, HEIGHT);
        paint.ticks(batch, SetupColors.CONTROL, parentAlpha, x, y, width, HEIGHT, 6, 2);
        paint.ticks(batch, UiTheme.MINT, parentAlpha * hover, x, y, width, HEIGHT, 6, 2);
        chevron.setColor(SetupColors.mix(UiTheme.TEXT, UiTheme.MINT, hover));
        super.draw(batch, parentAlpha);
    }

    /** Puts the plate's left edge at {@code x}, its middle at {@code middle}. */
    void place(float x, float middle) {
        setPosition(MathUtils.round(x), MathUtils.round(middle - HEIGHT / 2));
    }
}
