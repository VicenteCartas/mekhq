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

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiTheme;

/**
 * Asks, over the whole new-campaign flow, whether the player means to quit MekHQ when they close the window: the page
 * dims under a dark plate that says what is lost, with a cream plate that quits, as Enter does, beside a ticked one that
 * stays, as Escape does. It holds every press while it shows.
 */
final class QuitPrompt extends Group {
    private static final float WIDTH = 440;
    private static final float PAD = 28;
    /** From the heading to the words under it, and from those to the plates. */
    private static final float HEADING_GAP = 12;
    private static final float BUTTONS_GAP = 28;
    private static final float BUTTON_GAP = 10;
    private static final float BUTTON_MIN = 112;
    private static final float BUTTON_PAD = 22;
    /** How dark the page goes under the plate, how far the plate rises as it shows, and how long either takes. */
    private static final float DIM = 0.72f;
    private static final float RISE = 10;
    private static final float SHOW = 0.16f;
    private static final float HIDE = 0.12f;
    private static final Color INK = UiTheme.tokenColor("text.onInverse");

    private final SetupPaint paint;
    private final Runnable quit;
    private final Label heading;
    private final Label words;
    private final Choice stay;
    private final Choice leave;
    private final float panelHeight;
    private float shown;
    private boolean open;

    QuitPrompt(UiKit ui, SetupPaint paint, Runnable quit) {
        this.paint = paint;
        this.quit = quit;
        setTransform(false);
        setTouchable(Touchable.disabled);
        setVisible(false);
        heading = ui.label(UiTheme.upper(getText("NewCampaign.quitTitle")), "hud-heading", 28, UiTheme.TEXT);
        heading.pack();
        words = ui.label(getText("NewCampaign.quit"), "hud-body", 15, SetupColors.SECOND);
        words.setWrap(true);
        words.setWidth(WIDTH - PAD * 2);
        words.setHeight(words.getPrefHeight());
        stay = new Choice(ui, getText("NewCampaign.quitStay"), false, this::hide);
        leave = new Choice(ui, getText("NewCampaign.quitLeave"), true, this::confirm);
        addActor(heading);
        addActor(words);
        addActor(stay);
        addActor(leave);
        panelHeight = PAD + heading.getHeight() + HEADING_GAP + words.getHeight() + BUTTONS_GAP + SetupBack.HEIGHT
              + PAD;
        // The dimmed page under the plate takes every press, so nothing beneath it moves
        addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                return true;
            }

            @Override
            public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY) {
                return true;
            }
        });
    }

    /** Whether the prompt is up, or going. */
    boolean open() {
        return open;
    }

    /** Shows the prompt over the page, unless it already shows. */
    void show() {
        if (open) {
            return;
        }
        open = true;
        clearActions();
        setVisible(true);
        setTouchable(Touchable.enabled);
        toFront();
        if (getStage() != null) {
            getStage().unfocusAll();
        }
    }

    /** Takes the prompt down, leaving the page as it was. */
    void hide() {
        if (!open) {
            return;
        }
        open = false;
        setTouchable(Touchable.disabled);
    }

    /** Answers a key while the prompt shows: Enter quits, Escape stays; the rest go nowhere. */
    boolean key(int keycode) {
        switch (keycode) {
            case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> confirm();
            case Input.Keys.ESCAPE -> hide();
            default -> {
            }
        }
        return true;
    }

    private void confirm() {
        if (open) {
            quit.run();
        }
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        shown = MathUtils.clamp(shown + (open ? delta / SHOW : -delta / HIDE), 0, 1);
        if (!open && shown == 0) {
            setVisible(false);
        }
        layOut();
    }

    private void layOut() {
        setSize(getStage() == null ? 0 : getStage().getWidth(), getStage() == null ? 0 : getStage().getHeight());
        float x = panelX();
        float y = MathUtils.round((getHeight() - panelHeight) / 2 - RISE * (1 - Interpolation.pow2Out.apply(shown)));
        float top = y + panelHeight - PAD;
        heading.setPosition(x + PAD, MathUtils.round(top - heading.getHeight()));
        words.setPosition(x + PAD, MathUtils.round(heading.getY() - HEADING_GAP - words.getHeight()));
        leave.setPosition(x + WIDTH - PAD - leave.getWidth(), y + PAD);
        stay.setPosition(leave.getX() - BUTTON_GAP - stay.getWidth(), y + PAD);
    }

    /** The plate's left edge, centred on the page. */
    private float panelX() {
        return MathUtils.round((getWidth() - WIDTH) / 2);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        float alpha = parentAlpha * Interpolation.pow2Out.apply(shown);
        if (alpha <= 0) {
            return;
        }
        paint.rect(batch, SetupColors.BASE, alpha * DIM, 0, 0, getWidth(), getHeight());
        float x = panelX();
        float y = stay.getY() - PAD;
        paint.rect(batch, SetupColors.PLATE, alpha, x, y, WIDTH, panelHeight);
        paint.frame(batch, SetupColors.SUBTLE, alpha, x, y, WIDTH, panelHeight, 1);
        super.draw(batch, alpha);
    }

    /** One of the prompt's two plates: cream for the one that quits, dark with corner ticks for the one that stays. */
    private final class Choice extends Group {
        private final Label name;
        private final boolean primary;
        private final ClickListener click;
        private float hover;

        Choice(UiKit ui, String text, boolean primary, Runnable chosen) {
            this.primary = primary;
            setTransform(false);
            setTouchable(Touchable.enabled);
            name = ui.label(text, "hud-medium", 12, primary ? INK : UiTheme.TEXT);
            name.setAlignment(Align.center);
            name.setTouchable(Touchable.disabled);
            name.pack();
            addActor(name);
            setSize(MathUtils.round(Math.max(BUTTON_MIN, name.getWidth() + BUTTON_PAD * 2)), SetupBack.HEIGHT);
            name.setPosition(MathUtils.round((getWidth() - name.getWidth()) / 2),
                  MathUtils.round((getHeight() - name.getHeight()) / 2));
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    chosen.run();
                }
            };
            addListener(click);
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
            float height = getHeight();
            if (primary) {
                paint.rect(batch, SetupColors.INVERSE, parentAlpha, x, y, width, height);
                // Pointed at, the cream leans toward its ink, as the plate going on does
                paint.rect(batch, INK, parentAlpha * hover * 0.1f, x, y, width, height);
            } else {
                paint.rect(batch, SetupColors.PLATE, parentAlpha, x, y, width, height);
                paint.rect(batch, SetupColors.HOVER, parentAlpha * hover, x, y, width, height);
                paint.ticks(batch, SetupColors.CONTROL, parentAlpha, x, y, width, height, 6, 2);
                paint.ticks(batch, UiTheme.MINT, parentAlpha * hover, x, y, width, height, 6, 2);
            }
            super.draw(batch, parentAlpha);
        }
    }
}
