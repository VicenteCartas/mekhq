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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.FloatArray;
import jakarta.annotation.Nullable;
import megamek.client.ratgenerator.RATGenerator;
import megamek.client.ui.gdx.UiButton;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiTheme;
import mekhq.gui.gdx.hub.AllegianceChoices.Choice;
import mekhq.gui.gdx.hub.AllegianceChoices.Tab;

/**
 * The new-campaign flow's second step: who the force fights for. Along the bottom the mercenaries' own card, the one
 * suggested, beside the factions that can be sworn to, in tabs of eight a page; the map above lights the territory of
 * the faction pointed at or chosen, and the button goes on as the one chosen.
 */
final class AllegianceStep extends Group {
    /** What the page asks of the flow. */
    interface Listener {
        /** The player chose {@code choice}; null for the mercenaries. */
        void chose(@Nullable Choice choice);

        /** The player went on as {@code choice}; null for the mercenaries. */
        void proceed(@Nullable Choice choice);
    }

    private static final float MARGIN = 40;
    /** The cards' band: its bottom above the screen's and its height. */
    private static final float BAND_BOTTOM = 40;
    private static final float BAND_HEIGHT = 258;
    private static final float MERCENARY_WIDTH = 384;
    private static final float MERCENARY_EMBLEM = 68;
    private static final float GRID_GAP = 22;
    private static final float GAP = 14;
    private static final float ROW_GAP = 10;
    private static final int COLUMNS = 4;
    private static final int ROWS = 2;
    private static final int PER_PAGE = COLUMNS * ROWS;
    /** Where the grid starts below the band's top, under the tabs. */
    private static final float GRID_TOP = 40;
    private static final float TAB_SPACE = 30;
    private static final float CARD_EMBLEM = 56;
    /** Where a card's name starts, and the room its text keeps from the card's right edge. */
    private static final float TEXT_X = 96;
    private static final float TEXT_RIGHT = 10;
    private static final float NAME_SIZE = 15;
    private static final float NAME_SIZE_LONG = 13;
    private static final float TAG_HEIGHT = 17;
    private static final float CHIP_HEIGHT = 26;
    private static final float CONTINUE_WIDTH = 308;
    private static final float CONTINUE_HEIGHT = 48;
    /** The button's bottom above the band's top. */
    private static final float CONTINUE_ABOVE = 50;
    private static final int CARD_EMBLEM_TEXELS = 112;
    private static final int MERCENARY_EMBLEM_TEXELS = 136;
    /** How much of the way to white a faction's colour goes on its emblem, to read on the dark cards. */
    private static final float EMBLEM_LIGHT = 0.35f;
    private static final Color CARD_HOVER = new Color(28 / 255f, 36 / 255f, 38 / 255f, 0.95f);

    private final UiKit ui;
    private final SetupPaint paint;
    private final SetupImages images;
    private final Listener listener;
    private final Label heading;
    private final Label subtitle;
    private final Label hint;
    private final MercenaryCard mercenary;
    private final List<TabButton> tabs = new ArrayList<>();
    private final Pager pager;
    private final List<FactionCard> cards = new ArrayList<>();
    private final Label none;
    private final UiButton proceed;
    private final Label note;
    /** Each emblem read so far, by its file: the emblem and its glow; empty while they are read. */
    private final Map<String, Texture[]> emblems = new HashMap<>();
    private Map<Tab, List<Choice>> choices = Map.of();
    private Tab tab = Tab.POWERS;
    private int page;
    private @Nullable Choice chosen;
    private int year;
    private boolean busy;
    private boolean failed;
    private float bandTop;
    /** Where the active tab's underline is, easing to it when the tab changes. */
    private float underlineX;
    private float underlineWidth;

    AllegianceStep(UiKit ui, SetupPaint paint, SetupImages images, Listener listener) {
        this.ui = ui;
        this.paint = paint;
        this.images = images;
        this.listener = listener;
        setTransform(false);
        heading = ui.label(UiTheme.upper(getText("NewCampaign.allegiance.heading")), "hud-heading", 40,
              UiTheme.TEXT);
        subtitle = ui.label("", "hud-body", 16, SetupColors.SECOND);
        hint = ui.label(getText("NewCampaign.allegiance.hint"), "hud-body", 13, SetupColors.MUTED);
        none = ui.label("", "hud-body", 14, SetupColors.MUTED);
        note = ui.label("", "hud-body", 13, SetupColors.MUTED);
        note.setAlignment(Align.center);
        for (Label label : new Label[] { heading, subtitle, hint, none, note }) {
            label.setTouchable(Touchable.disabled);
            addActor(label);
        }
        mercenary = new MercenaryCard();
        addActor(mercenary);
        for (Tab each : Tab.values()) {
            TabButton button = new TabButton(each);
            tabs.add(button);
            addActor(button);
        }
        pager = new Pager();
        addActor(pager);
        for (int i = 0; i < PER_PAGE; i++) {
            FactionCard card = new FactionCard();
            cards.add(card);
            addActor(card);
        }
        proceed = ui.button("button-primary", null, "", null);
        UiKit.size(proceed.getLabel(), UiTheme.CAPS_FONT, 16);
        UiKit.onChange(proceed, () -> {
            if (!busy) {
                listener.proceed(chosen);
            }
        });
        addActor(proceed);
        images.load(SetupImages.emblem(RATGenerator.getGenericFactionLogoFile("MERC"), MERCENARY_EMBLEM_TEXELS), true,
              List.of(texture -> mercenary.emblem = texture, texture -> mercenary.glow = texture));
        show(tab, 0);
        choose(null);
    }

    /** Offers {@code offered}, the factions of year {@code shownYear} by tab, keeping the one chosen if it still is. */
    void choices(Map<Tab, List<Choice>> offered, int shownYear) {
        choices = offered;
        year = shownYear;
        subtitle.setText(getFormattedText("NewCampaign.allegiance.subtitle", String.valueOf(shownYear)));
        Choice kept = null;
        if (chosen != null) {
            for (Tab each : Tab.values()) {
                for (Choice choice : offered.getOrDefault(each, List.of())) {
                    if (kept == null && choice.code().equals(chosen.code())) {
                        kept = choice;
                    }
                }
            }
        }
        if (kept == null) {
            show(tab, 0);
        } else {
            reveal(kept);
        }
        choose(kept);
    }

    /** Chooses the faction {@code code}, showing its tab and page; the mercenaries for null or one not offered. */
    void select(@Nullable String code) {
        for (Tab each : Tab.values()) {
            for (Choice choice : choices.getOrDefault(each, List.of())) {
                if (choice.code().equals(code)) {
                    reveal(choice);
                    choose(choice);
                    return;
                }
            }
        }
        choose(null);
    }

    /** The year the factions offered are of; 0 before any are. */
    int year() {
        return year;
    }

    /** The faction chosen; null for the mercenaries. */
    @Nullable Choice chosen() {
        return chosen;
    }

    /**
     * The faction whose territory the map should light: the one pointed at, else the one chosen; null for the
     * mercenaries, who hold none.
     */
    @Nullable Choice lit() {
        for (FactionCard card : cards) {
            if (card.isVisible() && card.click.isOver()) {
                return card.choice;
            }
        }
        return mercenary.click.isOver() ? null : chosen;
    }

    /** Shows the next page of the tab, or the one before when {@code by} is negative. */
    void page(int by) {
        show(tab, page + by);
    }

    /** Shows the next tab, or the one before when {@code by} is negative. */
    void tab(int by) {
        int count = Tab.values().length;
        show(Tab.values()[(tab.ordinal() + by + count) % count], 0);
    }

    /** Whether the page is waiting for the campaign to be built: it cannot go on again until it fails. */
    void busy(boolean waiting) {
        busy = waiting;
        failed = false;
        proceed.setDisabled(waiting);
        tell();
    }

    /** The campaign could not be built, for {@code reason}; the page can go on again. */
    void failed(String reason) {
        busy(false);
        failed = true;
        note.setColor(SetupColors.DANGER);
        note.setText(getFormattedText("NewCampaign.era.failed", reason));
        place();
    }

    private void choose(@Nullable Choice choice) {
        chosen = choice;
        String name = choice == null ? getText("NewCampaign.allegiance.mercenary") : choice.name();
        proceed.setText(ui.cased("button", getFormattedText("NewCampaign.allegiance.continue", name)));
        if (!failed) {
            tell();
        }
        place();
        listener.chose(choice);
    }

    private void tell() {
        note.setColor(SetupColors.MUTED);
        if (busy) {
            note.setText(getText("NewCampaign.era.building"));
        } else {
            note.setText(chosen == null ? getText("NewCampaign.allegiance.later") : "");
        }
    }

    /** Shows the tab and page holding {@code choice}. */
    private void reveal(Choice choice) {
        for (Tab each : Tab.values()) {
            List<Choice> listed = choices.getOrDefault(each, List.of());
            for (int i = 0; i < listed.size(); i++) {
                if (listed.get(i).code().equals(choice.code())) {
                    show(each, i / PER_PAGE);
                    return;
                }
            }
        }
    }

    private void show(Tab shownTab, int wantedPage) {
        tab = shownTab;
        List<Choice> listed = choices.getOrDefault(shownTab, List.of());
        int pages = Math.max(1, (listed.size() + PER_PAGE - 1) / PER_PAGE);
        page = MathUtils.clamp(wantedPage, 0, pages - 1);
        for (int i = 0; i < PER_PAGE; i++) {
            int index = page * PER_PAGE + i;
            cards.get(i).show(index < listed.size() ? listed.get(index) : null);
        }
        for (TabButton button : tabs) {
            button.count(choices.getOrDefault(button.tab, List.of()).size());
        }
        pager.show(page, pages);
        none.setText(listed.isEmpty() && year > 0
              ? getFormattedText("NewCampaign.allegiance.none", String.valueOf(year)) : "");
        place();
    }

    /** Lays the page out over a stage {@code width} by {@code height}. */
    void layout(float width, float height) {
        setSize(width, height);
        place();
        underlineX = tabs.get(tab.ordinal()).getX();
        underlineWidth = tabs.get(tab.ordinal()).getWidth();
    }

    private void place() {
        float width = getWidth();
        float height = getHeight();
        if (width <= 0) {
            return;
        }
        heading.pack();
        heading.setPosition(MARGIN, MathUtils.round(height - 108 - heading.getHeight()));
        subtitle.pack();
        subtitle.setPosition(MARGIN, MathUtils.round(height - 162 - subtitle.getHeight()));
        hint.pack();
        hint.setPosition(MARGIN, MathUtils.round(height - 186 - hint.getHeight()));

        bandTop = BAND_BOTTOM + BAND_HEIGHT;
        mercenary.place(MARGIN, BAND_BOTTOM, MERCENARY_WIDTH, BAND_HEIGHT);
        float gridX = MARGIN + MERCENARY_WIDTH + GRID_GAP;
        float gridWidth = width - MARGIN - gridX;
        float tabX = gridX;
        for (TabButton button : tabs) {
            button.place(tabX, bandTop);
            tabX += button.getWidth() + TAB_SPACE;
        }
        pager.setPosition(width - MARGIN - pager.getWidth(), MathUtils.round(bandTop - 26));
        float cardWidth = MathUtils.floor((gridWidth - GAP * (COLUMNS - 1)) / COLUMNS);
        float cardHeight = MathUtils.floor((BAND_HEIGHT - GRID_TOP - ROW_GAP * (ROWS - 1)) / ROWS);
        for (int i = 0; i < cards.size(); i++) {
            int column = i % COLUMNS;
            int row = i / COLUMNS;
            cards.get(i).place(gridX + column * (cardWidth + GAP),
                  bandTop - GRID_TOP - cardHeight - row * (cardHeight + ROW_GAP), cardWidth, cardHeight);
        }
        none.pack();
        none.setPosition(gridX, MathUtils.round(bandTop - GRID_TOP - 20 - none.getHeight()));

        proceed.pack();
        float proceedWidth = Math.max(CONTINUE_WIDTH, proceed.getPrefWidth() + 48);
        proceed.setSize(proceedWidth, CONTINUE_HEIGHT);
        proceed.setPosition(width - MARGIN - proceedWidth, bandTop + CONTINUE_ABOVE);
        note.pack();
        note.setWidth(proceedWidth);
        note.setPosition(proceed.getX(), MathUtils.round(proceed.getY() - 14 - note.getHeight()));
    }

    /**
     * Fills {@code boxes} with where the page's text and cards sit, x, y, right and top in stage units, for the map's
     * names to keep out of.
     */
    void keepOut(FloatArray boxes) {
        boxes.clear();
        float pad = 10;
        float right = Math.max(heading.getRight(), Math.max(subtitle.getRight(), hint.getRight()));
        boxes.addAll(MARGIN - pad, hint.getY() - pad, right + pad, heading.getTop() + pad);
        boxes.addAll(proceed.getX() - pad, note.getY() - pad, proceed.getRight() + pad, proceed.getTop() + pad);
        boxes.addAll(0, 0, getWidth(), bandTop + pad);
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        TabButton active = tabs.get(tab.ordinal());
        underlineX = SetupColors.ease(underlineX, active.getX(), delta * 0.8f);
        underlineWidth = SetupColors.ease(underlineWidth, active.getWidth(), delta * 0.8f);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        float alpha = parentAlpha * getColor().a;
        // Darker pools behind the heading and the button, so they read over the map's borders and names
        paint.spot(batch, SetupColors.BASE, alpha * 0.85f, -300, heading.getTop() - 230, 1300, 320);
        paint.spot(batch, SetupColors.BASE, alpha * 0.8f, proceed.getX() - 140, note.getY() - 70,
              proceed.getWidth() + 280, proceed.getTop() - note.getY() + 140);
        float gridX = tabs.get(0).getX();
        paint.rect(batch, SetupColors.SUBTLE, alpha, gridX, bandTop - 28, getWidth() - MARGIN - gridX, 1);
        paint.rect(batch, UiTheme.MINT, alpha, underlineX, bandTop - 29, underlineWidth, 2);
        super.draw(batch, parentAlpha);
    }

    /** The emblem and glow of {@code logo}, read once and then kept; null while they are read. */
    private Texture[] emblem(File logo) {
        String key = logo.getPath();
        Texture[] read = emblems.get(key);
        if (read == null) {
            Texture[] reading = new Texture[2];
            emblems.put(key, reading);
            images.load(SetupImages.emblem(logo, CARD_EMBLEM_TEXELS), true,
                  List.of(texture -> reading[0] = texture, texture -> reading[1] = texture));
            return reading;
        }
        return read;
    }

    /** The mercenaries' card: their emblem, what they are and what they get, lit when they are chosen. */
    private final class MercenaryCard extends Group {
        private final Label tag;
        private final Label title;
        private final Label text;
        private final List<Label> chips = new ArrayList<>();
        final ClickListener click;
        Texture emblem;
        Texture glow;
        private float lit;
        private float hover;

        MercenaryCard() {
            setTransform(false);
            tag = ui.label(UiTheme.upper(getText("NewCampaign.allegiance.recommended")), "hud-caption", 10.5f,
                  UiTheme.MINT);
            title = ui.label(UiTheme.upper(getText("NewCampaign.allegiance.mercenary.title")), "hud-heading", 24,
                  UiTheme.TEXT);
            text = ui.label(getText("NewCampaign.allegiance.mercenary.text"), "hud-body", 14, SetupColors.SECOND);
            text.setWrap(true);
            for (String key : new String[] { "employer", "halls", "colours" }) {
                chips.add(ui.label(getText("NewCampaign.allegiance.mercenary." + key), "hud-body", 13,
                      SetupColors.SECOND));
            }
            for (Label label : new Label[] { tag, title, text }) {
                label.setTouchable(Touchable.disabled);
                addActor(label);
            }
            for (Label chip : chips) {
                chip.setTouchable(Touchable.disabled);
                addActor(chip);
            }
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (getTapCount() > 1 && chosen == null && !busy) {
                        listener.proceed(null);
                    } else {
                        choose(null);
                    }
                }
            };
            addListener(click);
        }

        void place(float x, float y, float width, float height) {
            setBounds(MathUtils.round(x), MathUtils.round(y), width, height);
            tag.pack();
            tag.setPosition(10, MathUtils.round(height - 12 - tag.getHeight() / 2));
            title.pack();
            title.setPosition(118, MathUtils.round(height - 52 - title.getHeight()));
            float textWidth = width - 118 - 16;
            text.setWidth(textWidth);
            text.setHeight(text.getPrefHeight());
            text.setPosition(118, MathUtils.round(height - 88 - text.getHeight()));
            float chipX = 20;
            for (Label chip : chips) {
                chip.pack();
                chip.setPosition(chipX + 10, MathUtils.round(20 + (CHIP_HEIGHT - chip.getHeight()) / 2));
                chipX += chip.getWidth() + 20 + 8;
            }
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            lit = SetupColors.ease(lit, chosen == null ? 1 : 0, delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            title.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, Math.max(lit, hover)));
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            paint.rect(batch, SetupColors.mix(SetupColors.PANEL, CARD_HOVER, hover * (1 - lit)), parentAlpha, x, y,
                  width, height);
            float tagWidth = tag.getWidth() + 18;
            paint.rect(batch, SetupColors.TAG, parentAlpha, x + 2, y + height - 22, tagWidth, 20);
            if (emblem != null) {
                float ex = x + 62 - MERCENARY_EMBLEM / 2;
                float ey = y + height - 100 - MERCENARY_EMBLEM / 2;
                float pad = MERCENARY_EMBLEM * SetupImages.GLOW_PAD;
                paint.image(batch, glow, UiTheme.MINT, parentAlpha * (0.25f + 0.4f * Math.max(lit, hover)),
                      ex - pad, ey - pad, MERCENARY_EMBLEM + 2 * pad, MERCENARY_EMBLEM + 2 * pad);
                paint.image(batch, emblem, SetupColors.INVERSE, parentAlpha * (0.8f + 0.2f * lit), ex, ey,
                      MERCENARY_EMBLEM, MERCENARY_EMBLEM);
            }
            for (Label chip : chips) {
                paint.frame(batch, SetupColors.mix(SetupColors.SUBTLE, UiTheme.MINT, lit * 0.6f), parentAlpha,
                      chip.getX() + x - 10, y + 20, chip.getWidth() + 20, CHIP_HEIGHT, 1);
            }
            super.draw(batch, parentAlpha);
            paint.frame(batch, SetupColors.mix(SetupColors.SUBTLE, SetupColors.CONTROL, hover), parentAlpha
                  * (1 - lit), x, y, width, height, 1);
            paint.frame(batch, UiTheme.MINT, parentAlpha * lit, x, y, width, height, 1);
            paint.ticks(batch, UiTheme.MINT, parentAlpha * lit, x - 6, y - 6, width + 12, height + 12, 12, 2);
        }
    }

    /** A tab: its name and how many factions it holds, bright when it is shown. */
    private final class TabButton extends Group {
        private static final float HEIGHT = 28;

        private final Tab tab;
        private final Label name;
        private final Label count;
        private final ClickListener click;
        private float lit;
        private float hover;

        TabButton(Tab tab) {
            this.tab = tab;
            setTransform(false);
            setTouchable(Touchable.enabled);
            name = ui.label(UiTheme.upper(tab.title()), "hud-button", 13, SetupColors.SECOND);
            count = ui.label("", "hud-body", 12, SetupColors.MUTED);
            for (Label label : new Label[] { name, count }) {
                label.setTouchable(Touchable.disabled);
                addActor(label);
            }
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    show(TabButton.this.tab, 0);
                }
            };
            addListener(click);
        }

        void count(int held) {
            count.setText(String.valueOf(held));
        }

        void place(float x, float bandTop) {
            name.pack();
            count.pack();
            name.setPosition(0, MathUtils.round(HEIGHT - 4 - name.getHeight()));
            count.setPosition(MathUtils.round(name.getWidth() + 6),
                  MathUtils.round(name.getY() + (name.getHeight() - count.getHeight()) / 2));
            setBounds(MathUtils.round(x), MathUtils.round(bandTop - HEIGHT), count.getRight(), HEIGHT);
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            lit = SetupColors.ease(lit, AllegianceStep.this.tab == tab ? 1 : 0, delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            name.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, Math.max(lit, hover)));
            count.setColor(SetupColors.mix(SetupColors.MUTED, UiTheme.MINT, lit));
        }
    }

    /** A chevron back, the page shown of how many, and a chevron on; shown when a tab holds more than a page. */
    private final class Pager extends Group {
        private static final float ARROW = 26;
        private static final float PAGE_WIDTH = 44;
        private static final int CHEVRON = 20;

        private final Label shown;
        private final Arrow earlier;
        private final Arrow later;

        Pager() {
            setTransform(false);
            setSize(2 * ARROW + PAGE_WIDTH, ARROW);
            earlier = new Arrow(-1, "chevron-left");
            later = new Arrow(1, "chevron-right");
            earlier.setPosition(0, 0);
            later.setPosition(ARROW + PAGE_WIDTH, 0);
            shown = ui.label("", "hud-body", 12, SetupColors.SECOND);
            shown.setAlignment(Align.center);
            shown.setTouchable(Touchable.disabled);
            addActor(shown);
            addActor(earlier);
            addActor(later);
        }

        void show(int page, int pages) {
            setVisible(pages > 1);
            shown.setText(getFormattedText("NewCampaign.allegiance.page", String.valueOf(page + 1),
                  String.valueOf(pages)));
            shown.pack();
            shown.setBounds(ARROW, MathUtils.round((ARROW - shown.getHeight()) / 2), PAGE_WIDTH, shown.getHeight());
            earlier.open = page > 0;
            later.open = page < pages - 1;
        }

        /** A chevron that turns the page {@code by}. */
        private final class Arrow extends Group {
            private final Image chevron;
            private final ClickListener click;
            boolean open = true;
            private float hover;

            Arrow(int by, String icon) {
                setTransform(false);
                setSize(ARROW, ARROW);
                setTouchable(Touchable.enabled);
                chevron = ui.icon(icon, CHEVRON, UiTheme.TEXT);
                chevron.setTouchable(Touchable.disabled);
                chevron.setSize(CHEVRON, CHEVRON);
                chevron.setPosition((ARROW - CHEVRON) / 2, (ARROW - CHEVRON) / 2);
                addActor(chevron);
                click = new ClickListener() {
                    @Override
                    public void clicked(InputEvent event, float x, float y) {
                        if (open) {
                            page(by);
                        }
                    }
                };
                addListener(click);
            }

            @Override
            public void act(float delta) {
                super.act(delta);
                hover = SetupColors.ease(hover, open && click.isOver() ? 1 : 0, delta);
            }

            @Override
            public void draw(Batch batch, float parentAlpha) {
                paint.rect(batch, SetupColors.HOVER, parentAlpha * hover, getX(), getY(), ARROW, ARROW);
                chevron.setColor(open ? SetupColors.mix(SetupColors.SECOND, UiTheme.MINT, hover) : SetupColors.MUTED);
                chevron.getColor().a = open ? 1 : 0.35f;
                super.draw(batch, parentAlpha);
            }
        }
    }

    /** A faction's card: its emblem in its colour, its name and what it is, lit when it is chosen. */
    private final class FactionCard extends Group {
        private final Label name;
        private final Label sub;
        private final Label tag;
        final ClickListener click;
        private final Color tint = new Color();
        private final Color colour = new Color();
        @Nullable Choice choice;
        private @Nullable Texture[] emblem;
        private float lit;
        private float hover;

        FactionCard() {
            setTransform(false);
            name = ui.label("", "hud-name", NAME_SIZE, SetupColors.SECOND);
            name.setWrap(true);
            sub = ui.label("", "hud-body", 12, SetupColors.MUTED);
            tag = ui.label(UiTheme.upper(getText("NewCampaign.allegiance.advanced")), "hud-caption", 10,
                  UiTheme.AMBER);
            for (Label label : new Label[] { name, sub, tag }) {
                label.setTouchable(Touchable.disabled);
                addActor(label);
            }
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (choice == null) {
                        return;
                    }
                    if (getTapCount() > 1 && chosen == choice && !busy) {
                        listener.proceed(choice);
                    } else {
                        choose(choice);
                    }
                }
            };
            addListener(click);
        }

        void show(@Nullable Choice shown) {
            if (shown != choice) {
                hover = 0;
                lit = 0;
            }
            choice = shown;
            setVisible(shown != null);
            if (shown == null) {
                emblem = null;
                return;
            }
            name.setText(UiTheme.upper(shown.name()));
            sub.setText(shown.sub());
            tag.setVisible(shown.advanced());
            colour.set((shown.rgb() << 8) | 0xFF);
            tint.set(colour).lerp(SetupColors.INVERSE, EMBLEM_LIGHT);
            emblem = emblem(shown.logo());
        }

        void place(float x, float y, float width, float height) {
            setBounds(MathUtils.round(x), MathUtils.round(y), width, height);
            if (choice == null) {
                return;
            }
            float textWidth = width - TEXT_X - TEXT_RIGHT;
            UiKit.size(name, "hud-name", NAME_SIZE);
            name.setWidth(textWidth);
            float line = name.getStyle().font.getLineHeight() / name.getStyle().font.getScaleY()
                  * name.getFontScaleY();
            if (name.getPrefHeight() > 2.5f * line) {
                UiKit.size(name, "hud-name", NAME_SIZE_LONG);
                name.invalidate();
            }
            name.setHeight(name.getPrefHeight());
            sub.pack();
            tag.pack();
            float tagBox = tag.isVisible() ? 8 + TAG_HEIGHT : 0;
            float block = name.getHeight() + 2 + sub.getHeight() + tagBox;
            float top = MathUtils.round((height + block) / 2);
            name.setPosition(TEXT_X, top - name.getHeight());
            sub.setPosition(TEXT_X, MathUtils.round(name.getY() - 2 - sub.getHeight()));
            tag.setPosition(TEXT_X + 6, MathUtils.round(sub.getY() - 8 - TAG_HEIGHT
                  + (TAG_HEIGHT - tag.getHeight()) / 2));
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            lit = SetupColors.ease(lit, choice != null && chosen != null && choice.code().equals(chosen.code())
                  ? 1 : 0, delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            name.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, Math.max(lit, hover)));
            sub.setColor(SetupColors.mix(SetupColors.MUTED, SetupColors.SECOND, Math.max(lit, hover)));
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            float shine = Math.max(lit, hover);
            paint.rect(batch, SetupColors.mix(SetupColors.PANEL, CARD_HOVER, shine), parentAlpha, x, y, width,
                  height);
            if (emblem != null && emblem[0] != null && emblem[1] != null) {
                float ex = x + 14;
                float ey = y + (height - CARD_EMBLEM) / 2;
                float pad = CARD_EMBLEM * SetupImages.GLOW_PAD;
                paint.image(batch, emblem[1], colour, parentAlpha * 0.6f * shine, ex - pad, ey - pad,
                      CARD_EMBLEM + 2 * pad, CARD_EMBLEM + 2 * pad);
                paint.image(batch, emblem[0], tint, parentAlpha * (0.85f + 0.15f * shine), ex, ey, CARD_EMBLEM,
                      CARD_EMBLEM);
            }
            if (tag.isVisible()) {
                paint.frame(batch, UiTheme.AMBER, parentAlpha * 0.9f, x + TEXT_X, y + tag.getY()
                      - (TAG_HEIGHT - tag.getHeight()) / 2, tag.getWidth() + 12, TAG_HEIGHT, 1);
            }
            super.draw(batch, parentAlpha);
            paint.frame(batch, SetupColors.CONTROL, parentAlpha * hover * (1 - lit), x, y, width, height, 1);
            paint.frame(batch, UiTheme.MINT, parentAlpha * lit, x, y, width, height, 1);
            paint.ticks(batch, UiTheme.MINT, parentAlpha * lit, x - 5, y - 5, width + 10, height + 10, 10, 2);
        }
    }
}
