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

import static mekhq.utilities.MHQInternationalization.getFormattedText;
import static mekhq.utilities.MHQInternationalization.getText;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.FloatArray;
import megamek.client.ui.gdx.UiButton;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiTheme;

/**
 * The new-campaign flow's first step: which era, and which year in it, the campaign starts in. A card for each era
 * along the bottom, the chosen era told above them with its famous start dates and a stepper through its every year,
 * and the button that starts the campaign there.
 */
final class EraStep extends Group {
    /** What the page asks of the flow. */
    interface Listener {
        /** The player looked at year {@code year}. */
        void year(int year);

        /** The player chose to start in year {@code year}. */
        void begin(int year);
    }

    /**
     * An era: its years, first to last; its emblem in data/images/universe; the art its card shows, cut to
     * {@code box} (left, top, right, bottom) in data/images/misc and centred on its focus; and the start dates it
     * offers, the first chosen with the era.
     */
    record Era(String key, int first, int last, String emblem, String art, int[] box, float focusX, float focusY,
          int... years) {
        String name() {
            return getText("NewCampaign.era." + key + ".name");
        }

        String span() {
            return last >= LAST_YEAR ? first + "+" : first + "\u2013" + last;
        }
    }

    static final List<Era> ERAS = List.of(
          new Era("starLeague", 2571, 2780, "era_starleague.png", "megamek_splash_spooky_uhd.png",
                new int[] { 650, 0, 1952, 760 }, 0.5f, 0.3f, 2750, 2765),
          new Era("successionWars", 2781, 3049, "era_sw.png", "MekHQ Start_uhd.png",
                new int[] { 560, 0, 1977, 900 }, 0.4f, 0.4f, 3025, 3039, 3049),
          new Era("clanInvasion", 3050, 3061, "era_claninvasion.png", "megamek_splash_uhd.png",
                new int[] { 0, 0, 1350, 820 }, 0.5f, 0.4f, 3050, 3052, 3059),
          new Era("civilWar", 3062, 3067, "era_civilwar.png", "MekHQ Load_uhd.png",
                new int[] { 300, 0, 1977, 1000 }, 0.5f, 0.5f, 3062, 3067),
          new Era("jihad", 3068, 3080, "era_jihad.png", "mml_start_uhd.jpg",
                new int[] { 1380, 0, 1977, 560 }, 0.5f, 0.5f, 3068),
          new Era("darkAge", 3081, 3150, "era_darkage.png", "mml_load_uhd.jpg",
                new int[] { 0, 0, 1500, 900 }, 0.5f, 0.5f, 3081, 3132),
          new Era("ilClan", 3151, 3152, "era_ilclan.png", "mml_start_uhd.jpg",
                new int[] { 1440, 560, 1977, 1112 }, 0.5f, 0.5f, 3151));
    static final int FIRST_YEAR = 2571;
    static final int LAST_YEAR = 3152;
    /** The year the page opens on, the classic start. */
    static final int DEFAULT_YEAR = 3025;
    /** The era the page suggests to a first campaign. */
    private static final int RECOMMENDED = 1;

    private static final float MARGIN = 40;
    private static final float GAP = 14;
    private static final float CARD_HEIGHT = 262;
    private static final float ART_HEIGHT = 128;
    /** The cards' bottom above the screen's. */
    private static final float CARD_BOTTOM = 44;
    /** The told era's top above the cards' top, and its emblem. */
    private static final float DETAIL = 214;
    private static final float EMBLEM = 120;
    private static final float CARD_EMBLEM = 56;
    /** Where the told era's text starts, and the most its flavour runs across. */
    private static final float TEXT_X = 176;
    private static final float FLAVOUR_WIDTH = 560;
    private static final float BEGIN_WIDTH = 236;
    private static final float BEGIN_HEIGHT = 48;
    private static final float CHIP_HEIGHT = 30;
    /** How long a held step waits before it repeats, and then between repeats, in seconds. */
    private static final float HOLD_DELAY = 0.4f;
    private static final float HOLD_REPEAT = 0.07f;
    /** The art's texels: twice the comp's card, for sharpness on a doubled display. */
    private static final int ART_WIDTH_TEXELS = 364;
    private static final int ART_HEIGHT_TEXELS = 256;
    private static final int EMBLEM_TEXELS = 240;

    private final UiKit ui;
    private final UiKit chipKit;
    private final SetupPaint paint;
    private final Listener listener;
    private final Label heading;
    private final Label subtitle;
    private final Label title;
    private final Label flavour;
    private final Table chips = new Table();
    private final List<UiButton> chipButtons = new ArrayList<>();
    private final YearStepper stepper;
    private final UiButton begin;
    private final Label status;
    private final List<Card> cards = new ArrayList<>();
    private int year;
    private int era = -1;
    private boolean busy;
    private boolean refreshing;
    /** How far the told era has faded in since it changed, 0 to 1. */
    private float told = 1;
    private float detailTop;
    /** The way a held step goes, 0 when none is held, and how long until it next repeats. */
    private int held;
    private float holdWait;

    EraStep(UiKit ui, UiKit chipKit, SetupPaint paint, SetupImages images, Listener listener) {
        this.ui = ui;
        this.chipKit = chipKit;
        this.paint = paint;
        this.listener = listener;
        setTransform(false);
        heading = ui.label(UiTheme.upper(getText("NewCampaign.era.heading")), "hud-heading", 40, UiTheme.TEXT);
        subtitle = ui.label(getText("NewCampaign.era.subtitle"), "hud-body", 16, SetupColors.SECOND);
        title = ui.label("", "hud-heading", 28, UiTheme.TEXT);
        flavour = ui.label("", "hud-body", 15, SetupColors.SECOND);
        flavour.setWrap(true);
        stepper = new YearStepper();
        begin = ui.button("button-primary", null, beginText(DEFAULT_YEAR), null);
        UiKit.size(begin.getLabel(), UiTheme.CAPS_FONT, 16);
        UiKit.onChange(begin, () -> {
            if (!busy) {
                listener.begin(year);
            }
        });
        status = ui.label("", "hud-body", 13, SetupColors.MUTED);
        status.setAlignment(Align.right);
        for (Label label : new Label[] { heading, subtitle, title, flavour, status }) {
            label.setTouchable(Touchable.disabled);
        }
        addActor(heading);
        addActor(subtitle);
        addActor(title);
        addActor(flavour);
        addActor(chips);
        addActor(stepper);
        addActor(begin);
        addActor(status);
        for (int i = 0; i < ERAS.size(); i++) {
            Card card = new Card(i);
            cards.add(card);
            addActor(card);
            Era shown = ERAS.get(i);
            images.load(SetupImages.cover(new File("data/images/misc", shown.art()), shown.box(), shown.focusX(),
                  shown.focusY(), ART_WIDTH_TEXELS, ART_HEIGHT_TEXELS, new float[] { 0.35f, 0.55f },
                  new float[] { 0.75f, 0.95f }), true, List.of(texture -> card.muted = texture,
                  texture -> card.vivid = texture));
            images.load(SetupImages.emblem(new File("data/images/universe", shown.emblem()), EMBLEM_TEXELS), true,
                  List.of(texture -> card.emblem = texture, texture -> card.glow = texture));
        }
        year(DEFAULT_YEAR);
        told = 1;
    }

    private static String beginText(int year) {
        return getFormattedText("NewCampaign.era.begin", String.valueOf(year));
    }

    /** The year shown. */
    int year() {
        return year;
    }

    /** The era of the year shown, as an index into {@link #ERAS}. */
    int era() {
        return era;
    }

    /** Shows era {@code index}, at its first start date. */
    void select(int index) {
        int clamped = MathUtils.clamp(index, 0, ERAS.size() - 1);
        if (clamped != era) {
            year(ERAS.get(clamped).years()[0]);
        }
    }

    /** Shows year {@code wanted}, kept within the eras offered. */
    void year(int wanted) {
        int shown = MathUtils.clamp(wanted, FIRST_YEAR, LAST_YEAR);
        int index = eraOf(shown);
        boolean newEra = index != era;
        year = shown;
        era = index;
        Era current = ERAS.get(index);
        if (newEra) {
            told = 0;
            flavour.setText(getText("NewCampaign.era." + current.key() + ".flavour"));
            chips.clearChildren();
            chipButtons.clear();
            for (int chipYear : current.years()) {
                UiButton chip = chipKit.button("button-toggle-compact", null,
                      getFormattedText("NewCampaign.era.chip", String.valueOf(chipYear), chipName(chipYear)), null);
                chip.setUserObject(chipYear);
                UiKit.onChange(chip, () -> {
                    if (!refreshing) {
                        year(chipYear);
                    }
                });
                chipButtons.add(chip);
                chips.add(chip).height(CHIP_HEIGHT).padRight(10);
            }
        }
        refreshing = true;
        for (UiButton chip : chipButtons) {
            chip.setChecked((Integer) chip.getUserObject() == shown);
        }
        refreshing = false;
        stepper.show(shown, current);
        String named = chipTitle(shown);
        title.setText(getFormattedText("NewCampaign.era.title", String.valueOf(shown),
              UiTheme.upper(named == null ? current.name() : named)));
        begin.setText(ui.cased("button", beginText(shown)));
        place();
        listener.year(shown);
    }

    /** Shows the next era, or the one before when {@code by} is negative. */
    void step(int by) {
        select(era + by);
    }

    /** Shows the year {@code by} years on from the one shown, kept within its era. */
    void stepYear(int by) {
        Era current = ERAS.get(era);
        int wanted = MathUtils.clamp(year + by, current.first(), current.last());
        if (wanted != year) {
            year(wanted);
        }
    }

    /** Steps the year {@code by} now, and again and again while it is held, until {@link #release()}. */
    void hold(int by) {
        held = by;
        holdWait = HOLD_DELAY;
        stepYear(by);
    }

    /** Stops the held step, if it goes the way {@code by} does. */
    void release(int by) {
        if (held == by) {
            held = 0;
        }
    }

    /** Whether the page is waiting for the campaign to be built: it cannot be begun again until it fails. */
    void busy(boolean waiting) {
        busy = waiting;
        begin.setDisabled(waiting);
        status.setColor(SetupColors.MUTED);
        status.setText(waiting ? getText("NewCampaign.era.building") : "");
    }

    /** The campaign could not be built, for {@code reason}; the page can be begun again. */
    void failed(String reason) {
        busy(false);
        status.setColor(SetupColors.DANGER);
        status.setText(getFormattedText("NewCampaign.era.failed", reason));
    }

    private static int eraOf(int year) {
        for (int i = 0; i < ERAS.size(); i++) {
            if (year <= ERAS.get(i).last()) {
                return i;
            }
        }
        return ERAS.size() - 1;
    }

    private static String chipName(int year) {
        return getText("NewCampaign.era.year." + year + ".chip");
    }

    private static String chipTitle(int year) {
        for (Era each : ERAS) {
            for (int offered : each.years()) {
                if (offered == year) {
                    return getText("NewCampaign.era.year." + year + ".title");
                }
            }
        }
        return null;
    }

    /** Lays the page out over a stage {@code width} by {@code height}. */
    void layout(float width, float height) {
        setSize(width, height);
        place();
    }

    private void place() {
        float width = getWidth();
        float height = getHeight();
        if (width <= 0) {
            return;
        }
        heading.pack();
        heading.setPosition(MathUtils.round((width - heading.getWidth()) / 2),
              MathUtils.round(height - 92 - heading.getHeight()));
        subtitle.pack();
        subtitle.setPosition(MathUtils.round((width - subtitle.getWidth()) / 2),
              MathUtils.round(height - 144 - subtitle.getHeight()));

        float cardWidth = MathUtils.floor((width - 2 * MARGIN - GAP * (ERAS.size() - 1)) / ERAS.size());
        for (int i = 0; i < cards.size(); i++) {
            cards.get(i).place(MARGIN + i * (cardWidth + GAP), CARD_BOTTOM, cardWidth, CARD_HEIGHT);
        }

        detailTop = CARD_BOTTOM + CARD_HEIGHT + DETAIL;
        title.pack();
        title.setPosition(TEXT_X, MathUtils.round(detailTop - 22 - title.getHeight()));
        float flavourWidth = Math.min(FLAVOUR_WIDTH, width - (MARGIN + TEXT_X) - BEGIN_WIDTH - 2 * MARGIN);
        flavour.setWidth(flavourWidth);
        flavour.pack();
        flavour.setWidth(flavourWidth);
        flavour.setPosition(TEXT_X, MathUtils.round(detailTop - 62 - flavour.getHeight()));
        chips.pack();
        chips.setPosition(TEXT_X, MathUtils.round(detailTop - 116 - CHIP_HEIGHT));
        stepper.setPosition(TEXT_X + chips.getWidth() + (chipButtons.isEmpty() ? 0 : 6), chips.getY());
        begin.setSize(BEGIN_WIDTH, BEGIN_HEIGHT);
        begin.setPosition(width - MARGIN - BEGIN_WIDTH, MathUtils.round(detailTop - 98 - BEGIN_HEIGHT));
        status.setWidth(width - 2 * MARGIN);
        status.setPosition(MARGIN, MathUtils.round(detailTop - 98 - BEGIN_HEIGHT - 10 - status.getPrefHeight()));
    }

    /**
     * Fills {@code boxes} with where the page's text and cards sit, x, y, right and top in stage units, for the map's
     * names to keep out of.
     */
    void keepOut(FloatArray boxes) {
        boxes.clear();
        float pad = 10;
        float headingLeft = Math.min(heading.getX(), subtitle.getX());
        float headingRight = Math.max(heading.getRight(), subtitle.getRight());
        boxes.addAll(headingLeft - pad, subtitle.getY() - pad, headingRight + pad, heading.getTop() + pad);
        float detailRight = Math.max(Math.max(title.getRight(), flavour.getRight()),
              stepper.getRight());
        boxes.addAll(MARGIN - pad, chips.getY() - pad, detailRight + pad, detailTop + pad);
        boxes.addAll(begin.getX() - pad, Math.min(begin.getY(), status.getY()) - pad, begin.getRight() + pad,
              begin.getTop() + pad);
        boxes.addAll(0, 0, getWidth(), CARD_BOTTOM + CARD_HEIGHT + pad);
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        told = SetupColors.ease(told, 1, delta * 0.6f);
        if (held != 0) {
            holdWait -= delta;
            if (holdWait <= 0) {
                holdWait += HOLD_REPEAT;
                stepYear(held);
            }
        }
        title.getColor().a = told;
        flavour.getColor().a = told;
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        float alpha = parentAlpha * getColor().a;
        // Darker pools behind the heading and the told era, so their text reads over the map's borders and names
        paint.spot(batch, SetupColors.BASE, alpha * 0.85f, (getWidth() - 1100) / 2,
              heading.getY() + heading.getHeight() - 200, 1100, 300);
        paint.spot(batch, SetupColors.BASE, alpha * 0.95f, -460, detailTop - 300, 1560, 380);
        Card shown = cards.get(era);
        if (shown.emblem != null) {
            float x = MARGIN;
            float y = detailTop - 10 - EMBLEM;
            float pad = EMBLEM * SetupImages.GLOW_PAD;
            paint.image(batch, shown.glow, UiTheme.MINT, alpha * 0.55f * told, x - pad, y - pad,
                  EMBLEM + 2 * pad, EMBLEM + 2 * pad);
            paint.image(batch, shown.emblem, SetupColors.INVERSE, alpha * told, x, y, EMBLEM, EMBLEM);
        }
        super.draw(batch, parentAlpha);
    }

    /** An era's card: its art, emblem, name, years and hook, lit when its era is shown. */
    private final class Card extends Group {
        private final int index;
        private final Label name;
        private final Label span;
        private final Label hook;
        private final Label tag;
        private final ClickListener click;
        Texture muted;
        Texture vivid;
        Texture emblem;
        Texture glow;
        private float lit;
        private float hover;

        Card(int index) {
            this.index = index;
            setTransform(false);
            Era shown = ERAS.get(index);
            name = ui.label(UiTheme.upper(shown.name()), "hud-name", 17, SetupColors.SECOND);
            span = ui.label(shown.span(), "hud-body", 13, SetupColors.MUTED);
            hook = ui.label(getText("NewCampaign.era." + shown.key() + ".hook"), "hud-body", 13, SetupColors.MUTED);
            hook.setWrap(true);
            hook.setAlignment(Align.top);
            name.setAlignment(Align.center);
            span.setAlignment(Align.center);
            tag = ui.label(UiTheme.upper(getText("NewCampaign.era.recommended")), "hud-caption", 10, UiTheme.MINT);
            for (Label label : new Label[] { name, span, hook, tag }) {
                label.setTouchable(Touchable.disabled);
                addActor(label);
            }
            tag.setVisible(index == RECOMMENDED);
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    select(Card.this.index);
                }
            };
            addListener(click);
        }

        void place(float x, float y, float width, float height) {
            setBounds(MathUtils.round(x), MathUtils.round(y), width, height);
            name.pack();
            name.setWidth(width);
            name.setPosition(0, MathUtils.round(height - ART_HEIGHT - 36 - name.getHeight()));
            span.pack();
            span.setWidth(width);
            span.setPosition(0, MathUtils.round(height - ART_HEIGHT - 62 - span.getHeight()));
            hook.setWidth(width - 24);
            hook.pack();
            hook.setWidth(width - 24);
            hook.setPosition(12, MathUtils.round(height - ART_HEIGHT - 86 - hook.getHeight()));
            tag.pack();
            tag.setPosition(MathUtils.round((width - tag.getWidth()) / 2), MathUtils.round(height - 14 - tag
                  .getHeight()));
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            lit = SetupColors.ease(lit, index == era ? 1 : 0, delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            name.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, Math.max(lit, hover)));
            span.setColor(SetupColors.mix(SetupColors.MUTED, UiTheme.MINT, lit));
            hook.setColor(SetupColors.mix(SetupColors.MUTED, SetupColors.SECOND, Math.max(lit, hover * 0.6f)));
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            float artY = y + height - ART_HEIGHT;
            paint.rect(batch, SetupColors.PANEL, parentAlpha, x, y, width, height);
            if (muted != null) {
                paint.cover(batch, muted, parentAlpha, x, artY, width, ART_HEIGHT);
                paint.cover(batch, vivid, parentAlpha * Math.max(lit, hover * 0.35f), x, artY, width, ART_HEIGHT);
            }
            paint.fade(batch, SetupColors.PANEL, parentAlpha, x, artY, width, 60, true);
            if (emblem != null) {
                float ex = x + (width - CARD_EMBLEM) / 2;
                float ey = artY + 30 - CARD_EMBLEM;
                float pad = CARD_EMBLEM * SetupImages.GLOW_PAD;
                paint.image(batch, glow, UiTheme.MINT, parentAlpha * 0.6f * lit, ex - pad, ey - pad,
                      CARD_EMBLEM + 2 * pad, CARD_EMBLEM + 2 * pad);
                paint.image(batch, emblem, SetupColors.mix(SetupColors.SECOND, SetupColors.INVERSE, lit),
                      parentAlpha * (0.8f + 0.2f * lit), ex, ey, CARD_EMBLEM, CARD_EMBLEM);
            }
            if (tag.isVisible()) {
                float tagWidth = tag.getWidth() + 16;
                float tagX = x + (width - tagWidth) / 2;
                float tagY = y + height - 30;
                paint.rect(batch, SetupColors.TAG, parentAlpha, tagX, tagY, tagWidth, 20);
                paint.frame(batch, UiTheme.MINT, parentAlpha, tagX, tagY, tagWidth, 20, 1);
            }
            super.draw(batch, parentAlpha);
            paint.frame(batch, SetupColors.mix(SetupColors.SUBTLE, SetupColors.CONTROL, hover), parentAlpha
                  * (1 - lit), x, y, width, height, 1);
            paint.frame(batch, UiTheme.MINT, parentAlpha * lit, x, y, width, height, 2);
            paint.ticks(batch, UiTheme.MINT, parentAlpha * lit, x - 6, y - 6, width + 12, height + 12, 12, 2);
        }
    }

    /**
     * The year shown between a chevron back and a chevron on, each a step through the era's years that repeats while
     * held; a chevron at the era's end dims.
     */
    private final class YearStepper extends Group {
        private static final float ARROW = 30;
        private static final float YEAR_WIDTH = 56;
        private static final int CHEVRON = 22;

        private final Label shown;
        private final Arrow earlier;
        private final Arrow later;

        YearStepper() {
            setTransform(false);
            setSize(2 * ARROW + YEAR_WIDTH, CHIP_HEIGHT);
            earlier = new Arrow(-1, "chevron-left");
            later = new Arrow(1, "chevron-right");
            earlier.setPosition(0, 0);
            later.setPosition(ARROW + YEAR_WIDTH, 0);
            shown = ui.label("", "hud-medium", 15, UiTheme.TEXT);
            shown.setAlignment(Align.center);
            shown.setTouchable(Touchable.disabled);
            addActor(shown);
            addActor(earlier);
            addActor(later);
        }

        void show(int year, Era era) {
            shown.setText(String.valueOf(year));
            shown.pack();
            shown.setBounds(ARROW, MathUtils.round((CHIP_HEIGHT - shown.getHeight()) / 2), YEAR_WIDTH,
                  shown.getHeight());
            earlier.open = year > era.first();
            later.open = year < era.last();
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            paint.rect(batch, SetupColors.PLATE, parentAlpha, x, y, getWidth(), CHIP_HEIGHT);
            paint.frame(batch, SetupColors.SUBTLE, parentAlpha, x, y, getWidth(), CHIP_HEIGHT, 1);
            super.draw(batch, parentAlpha);
        }

        /** A chevron that steps the year {@code by}, again and again while held. */
        private final class Arrow extends Group {
            private final Image chevron;
            private final ClickListener press;
            boolean open = true;
            private float hover;

            Arrow(int by, String icon) {
                setTransform(false);
                setSize(ARROW, CHIP_HEIGHT);
                setTouchable(Touchable.enabled);
                chevron = ui.icon(icon, CHEVRON, UiTheme.TEXT);
                chevron.setTouchable(Touchable.disabled);
                chevron.setSize(CHEVRON, CHEVRON);
                chevron.setPosition((ARROW - CHEVRON) / 2, (CHIP_HEIGHT - CHEVRON) / 2);
                addActor(chevron);
                press = new ClickListener() {
                    @Override
                    public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                        boolean pressed = super.touchDown(event, x, y, pointer, button);
                        if (pressed && open && !busy) {
                            hold(by);
                        }
                        return pressed;
                    }

                    @Override
                    public void touchUp(InputEvent event, float x, float y, int pointer, int button) {
                        super.touchUp(event, x, y, pointer, button);
                        release(by);
                    }
                };
                addListener(press);
            }

            @Override
            public void act(float delta) {
                super.act(delta);
                hover = SetupColors.ease(hover, open && press.isOver() ? 1 : 0, delta);
            }

            @Override
            public void draw(Batch batch, float parentAlpha) {
                paint.rect(batch, SetupColors.HOVER, parentAlpha * hover, getX(), getY(), ARROW, CHIP_HEIGHT);
                chevron.setColor(open ? SetupColors.mix(SetupColors.SECOND, UiTheme.MINT, hover) : SetupColors.MUTED);
                chevron.getColor().a = open ? 1 : 0.4f;
                super.draw(batch, parentAlpha);
            }
        }
    }
}
