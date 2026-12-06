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

import java.util.List;
import java.util.function.IntConsumer;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiTheme;

/**
 * The new-campaign flow's steps along the top of the screen: a dot and a name for each, the current one lit and
 * underlined, the finished ones showing what was chosen in them and going back to them when clicked.
 */
final class SetupStrip extends Group {
    /** The steps' keys, in order. */
    static final List<String> STEPS = List.of("era", "allegiance", "homeWorld", "company", "rules", "force",
          "support", "drop");
    private static final float DOT = 8;
    /** From the strip's top: the dot's middle, the names' top, the choices' top and the underline's middle. */
    static final float DOT_Y = 35;
    private static final float NAME_Y = 28;
    private static final float VALUE_Y = 45;
    private static final float LINE_Y = 51;
    /** From a dot's left edge to its name, and from a step's widest text to the next dot. */
    private static final float NAME_GAP = 16;
    private static final float STEP_GAP = 34;

    private final SetupPaint paint;
    private final Label[] names = new Label[STEPS.size()];
    private final Label[] values = new Label[STEPS.size()];
    private final ClickListener[] clicks = new ClickListener[STEPS.size()];
    private final float[] dots = new float[STEPS.size()];
    private int current;
    private float top;
    /** Seconds since the strip was made, for the caret's blink. */
    private float blink;

    SetupStrip(UiKit ui, SetupPaint paint, IntConsumer jump) {
        this.paint = paint;
        for (int i = 0; i < STEPS.size(); i++) {
            int step = i;
            names[i] = ui.label(UiTheme.upper(getText("NewCampaign.step." + STEPS.get(i))), "hud-caption", 11,
                  SetupColors.DIM);
            values[i] = ui.label("", "hud-body", 15, UiTheme.TEXT);
            values[i].setTouchable(Touchable.disabled);
            clicks[i] = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (step < current) {
                        jump.accept(step);
                    }
                }
            };
            names[i].addListener(clicks[i]);
            addActor(names[i]);
            addActor(values[i]);
        }
    }

    /**
     * Shows step {@code step} as the current one, the ones before finished, with the choices {@code chosen} in them,
     * one per step, and lays the strip out from ({@code x}, {@code top}). A choice for the current step shows as the
     * one it will make, in the accent.
     */
    void show(int step, List<String> chosen, float x, float top) {
        current = step;
        this.top = top;
        float at = x;
        for (int i = 0; i < STEPS.size(); i++) {
            dots[i] = at;
            Label name = names[i];
            name.setColor(i == step ? UiTheme.TEXT : SetupColors.SECOND);
            name.setTouchable(i < step ? Touchable.enabled : Touchable.disabled);
            name.pack();
            float left = at + NAME_GAP;
            name.setPosition(MathUtils.round(left), MathUtils.round(top - NAME_Y - name.getHeight()));
            Label value = values[i];
            value.setText(i <= step && i < chosen.size() ? chosen.get(i) : "");
            value.setColor(i == step ? UiTheme.MINT : UiTheme.TEXT);
            value.pack();
            value.setPosition(MathUtils.round(left), MathUtils.round(top - VALUE_Y - value.getHeight()));
            at = left + Math.max(name.getPrefWidth(), value.getText().length() == 0 ? 0 : value.getPrefWidth())
                  + STEP_GAP;
        }
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        for (int i = 0; i < STEPS.size(); i++) {
            float x = dots[i] + DOT / 2;
            float y = top - DOT_Y;
            if (i < current) {
                paint.dot(batch, SetupColors.DONE, parentAlpha, x, y, DOT, true);
            } else if (i == current) {
                paint.dot(batch, UiTheme.MINT, parentAlpha, x, y, DOT, true);
            } else {
                paint.dot(batch, SetupColors.MUTED, parentAlpha, x, y, DOT, false);
            }
        }
        float left = dots[current] + NAME_GAP;
        Label pending = values[current];
        if (pending.getText().length() == 0) {
            paint.rect(batch, UiTheme.MINT, parentAlpha, left, top - LINE_Y - 1, 18, 2);
        } else if (blink % 1.1f < 0.7f) {
            // A caret after the choice being made, as if it were still being written in
            paint.rect(batch, UiTheme.MINT, parentAlpha, pending.getX() + pending.getPrefWidth() + 2,
                  pending.getY() + 1, 1, pending.getHeight() - 2);
        }
        super.draw(batch, parentAlpha);
    }

    /** A finished step lights under the pointer. */
    @Override
    public void act(float delta) {
        super.act(delta);
        blink += delta;
        for (int i = 0; i < current; i++) {
            names[i].setColor(clicks[i].isOver() ? UiTheme.TEXT : SetupColors.SECOND);
        }
    }
}
