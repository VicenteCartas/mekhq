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
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiTheme;

/**
 * The plate in the new-campaign flow's top right corner that goes on to the next step, as Enter does: the back plate's
 * twin, cream while the step can go on and dark until it can, naming where it goes with a chevron after, and with what
 * the flow has to say, building or failing, under it.
 */
final class SetupForward extends Group {
    /** The chevron's box; its glyph fills about half of it. */
    private static final int CHEVRON = 22;
    /** The room left of the name, between it and the chevron's box, and right of the box. */
    private static final float LEFT = 16;
    private static final float SPACE = 2;
    private static final float RIGHT = 6;
    /** From the plate's bottom to the status under it, and the widest the status runs. */
    private static final float STATUS_GAP = 10;
    private static final float STATUS_WIDTH = 420;
    private static final Color INK = UiTheme.tokenColor("text.onInverse");

    private final SetupPaint paint;
    private final Image chevron;
    private final Label name;
    private final Label status;
    private final ClickListener click;
    private boolean disabled;
    private float hover;
    private float on = 1;

    SetupForward(UiKit ui, SetupPaint paint, Runnable forward) {
        this.paint = paint;
        setTransform(false);
        setTouchable(Touchable.enabled);
        chevron = ui.icon("chevron-right", CHEVRON, Color.WHITE);
        name = ui.label("", "hud-medium", 12, Color.WHITE);
        for (Actor actor : new Actor[] { chevron, name }) {
            actor.setTouchable(Touchable.disabled);
            addActor(actor);
        }
        status = ui.label("", "hud-body", 13, SetupColors.MUTED);
        status.setAlignment(Align.right);
        status.setWrap(true);
        status.setWidth(STATUS_WIDTH);
        status.setTouchable(Touchable.disabled);
        click = new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (!disabled) {
                    forward.run();
                }
            }
        };
        addListener(click);
        chevron.setSize(CHEVRON, CHEVRON);
    }

    /** Names where the plate goes, and fits the plate to it. */
    void label(String text) {
        name.setText(text);
        name.pack();
        name.setPosition(LEFT, MathUtils.round((SetupBack.HEIGHT - name.getHeight()) / 2));
        chevron.setPosition(LEFT + name.getWidth() + SPACE, (SetupBack.HEIGHT - CHEVRON) / 2f);
        float right = getRight();
        setSize(MathUtils.round(chevron.getX() + CHEVRON + RIGHT), SetupBack.HEIGHT);
        if (right > 0) {
            setX(right - getWidth());
        }
    }

    /** Whether the step cannot go on yet. */
    void disabled(boolean cannot) {
        disabled = cannot;
    }

    /** Says {@code text} under the plate, in {@code color}; nothing for an empty one. */
    void status(String text, Color color) {
        status.setText(text);
        status.setColor(color);
    }

    /** Whether something is said under the plate. */
    boolean saying() {
        return status.getText().length() > 0;
    }

    /** Puts the plate's right edge at {@code right}, its middle at {@code middle}. */
    void place(float right, float middle) {
        setPosition(MathUtils.round(right - getWidth()), MathUtils.round(middle - SetupBack.HEIGHT / 2));
    }

    /** The lowest the plate and what is said under it reach. */
    float bottom() {
        return saying() ? statusBottom() : getY();
    }

    private float statusBottom() {
        return getY() - STATUS_GAP - status.getPrefHeight();
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        hover = SetupColors.ease(hover, click.isOver() && !disabled ? 1 : 0, delta);
        on = SetupColors.ease(on, disabled ? 0 : 1, delta);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        float x = getX();
        float y = getY();
        float width = getWidth();
        float height = SetupBack.HEIGHT;
        paint.rect(batch, SetupColors.PLATE, parentAlpha, x, y, width, height);
        paint.ticks(batch, SetupColors.CONTROL, parentAlpha * (1 - on), x, y, width, height, 6, 2);
        paint.rect(batch, SetupColors.INVERSE, parentAlpha * on, x, y, width, height);
        // Pointed at, the cream leans toward its ink, as the primary buttons do
        paint.rect(batch, INK, parentAlpha * on * hover * 0.1f, x, y, width, height);
        Color ink = SetupColors.mix(SetupColors.DIM, INK, on);
        name.setColor(ink);
        chevron.setColor(ink);
        super.draw(batch, parentAlpha);
        if (saying()) {
            status.setHeight(status.getPrefHeight());
            status.setPosition(getRight() - STATUS_WIDTH, MathUtils.round(statusBottom()));
            status.draw(batch, parentAlpha);
        }
    }
}
