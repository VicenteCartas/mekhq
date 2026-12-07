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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.FloatArray;
import jakarta.annotation.Nullable;
import megamek.client.ui.gdx.UiButton;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiTheme;
import megamek.logging.MMLogger;
import mekhq.CampaignPreset;

/**
 * The new-campaign flow's fifth step: the rules the campaign is played by. Four rule sets each have a card with a
 * picture, how hard its fighting and its running of the company are, and what sets it apart; the other rule sets,
 * the user's own among them, sit below as chips, with one more read from a file. The rules chosen can be changed
 * one by one in MekHQ's campaign options, and are then marked tuned. The button starts the campaign with them.
 */
final class RulesStep extends Group {
    private static final MMLogger LOGGER = MMLogger.create(RulesStep.class);

    /** What the page asks of the flow. */
    interface Listener {
        /** The player chose another rule set. */
        void chose();

        /** The player went on with the rule set chosen. */
        void proceed();

        /**
         * The player asked to change the rules chosen, as {@link RulesStep#chosenRules} has them or else the preset itself;
         * {@code tuned} gets them changed on the GPU thread, or null when they cancel.
         */
        void fineTune(Consumer<CampaignPreset> tuned);

        /** The player asked for rules saved in a file; {@code loaded} gets them on the GPU thread, or null. */
        void loadRules(Consumer<CampaignPreset> loaded);
    }

    /** A rule set given its own card: its preset, its words, its picture and how hard it is. */
    private enum Featured {
        NEW_PLAYERS("1 - New Players Start Here", "newPlayers", "splash-repairs.jpg", 1.5f, 2, null),
        VETERAN("2 - Veteran Experience", "veteran", "splash-convoy.jpg", 3, 4, "recommended"),
        ARCADE("4 - Arcade Mode", "arcade", "splash-fight.jpg", 4, 1, null),
        MYNDO("3 - Myndo Madness", "myndo", "splash-postbattle.jpg", 4.5f, 5, "hard");

        final String title;
        final String key;
        final String art;
        /** Out of {@link #SCALE}, in halves. */
        final float combat;
        final int management;
        final String tag;

        Featured(String title, String key, String art, float combat, int management, String tag) {
            this.title = title;
            this.key = key;
            this.art = art;
            this.combat = combat;
            this.management = management;
            this.tag = tag;
        }
    }

    private static final String ART_FOLDER = "data/images/storysplash";
    private static final String SKULL = "data/images/misc/challenge_estimate_full.png";
    private static final String HALF_SKULL = "data/images/misc/challenge_estimate_half.png";
    private static final float MARGIN = SetupLayout.MARGIN;
    /** Where the cards start below the stage's top. */
    private static final float CARDS_TOP = 172;
    private static final float GAP = 16;
    /** The pictures' height: as much of the room left as there is, between these. */
    private static final float ART_MOST = 230;
    private static final float ART_LEAST = 120;
    /** The pictures, all 500 by 350, read whole: the cards cut them to their shape. */
    private static final int[] ART_BOX = { 0, 0, 500, 350 };
    private static final float PAD = 20;
    private static final float NAME_SIZE = 24;
    private static final float NAME_TOP = 14;
    private static final float ROWS_TOP = 16;
    private static final float ROW = 18;
    private static final float ROW_GAP = 10;
    private static final float RULE_GAP = 16;
    private static final float BULLET_GAP = 9;
    private static final float BOTTOM = 24;
    private static final int SCALE = 5;
    private static final float SKULL_SIZE = 18;
    private static final float SKULL_GAP = 3;
    private static final float SCALE_WIDTH = SCALE * SKULL_SIZE + (SCALE - 1) * SKULL_GAP;
    private static final float BAR_HEIGHT = 6;
    private static final float BULLET_TEXT = 16;
    private static final float TAG_HEIGHT = 20;
    /** The other rule sets' band below the cards: the caption's room and the chips'. */
    private static final float OTHERS_TOP = 46;
    private static final float CHIP_HEIGHT = 34;
    private static final float CHIP_GAP = 10;
    private static final float CHIP_PAD = 16;
    private static final float FOOT = 28;
    /** Between a chip's name and its tuned mark. */
    private static final float MARK_GAP = 10;
    private static final Color CARD_HOVER = new Color(28 / 255f, 36 / 255f, 38 / 255f, 0.95f);

    private final UiKit ui;
    private final SetupPaint paint;
    private final Listener listener;
    private final Label heading;
    private final Label subtitle;
    private final Label others;
    private final List<Card> cards = new ArrayList<>();
    private final List<Chip> chips = new ArrayList<>();
    /** The rule sets read from files, by the title their chip goes by. */
    private final Map<String, CampaignPreset> loaded = new HashMap<>();
    /** The rule sets the player changed, by title: they play in place of the preset or the file. */
    private final Map<String, CampaignPreset> tuned = new HashMap<>();
    private final UiButton fromFile;
    private final UiButton fineTune;
    private final UiButton reset;
    /** Whether a dialog asks the player for rules, so the buttons wait. */
    private boolean asking;
    private Texture skull;
    private Texture halfSkull;
    private String chosen = Featured.NEW_PLAYERS.title;
    private float cardsBottom;
    private float chipsBottom;

    RulesStep(UiKit ui, SetupPaint paint, SetupImages images, Listener listener) {
        this.ui = ui;
        this.paint = paint;
        this.listener = listener;
        setTransform(false);
        heading = ui.label(UiTheme.upper(getText("NewCampaign.rules.heading")), "hud-heading", 40, UiTheme.TEXT);
        subtitle = ui.label("", "hud-body", 16, SetupColors.SECOND);
        others = ui.label(UiTheme.upper(getText("NewCampaign.rules.others")), "hud-caption", 11, SetupColors.MUTED);
        for (Label label : new Label[] { heading, subtitle, others }) {
            label.setTouchable(Touchable.disabled);
            addActor(label);
        }
        for (Featured featured : Featured.values()) {
            Card card = new Card(featured);
            cards.add(card);
            addActor(card);
            images.load(SetupImages.cover(new File(ART_FOLDER, featured.art), ART_BOX, 0.5f, 0.5f, ART_BOX[2],
                  ART_BOX[3], new float[] { 0.2f, 0.5f }, new float[] { 1, 1 }), true, List.of(texture -> card.muted = texture,
                  texture -> card.vivid = texture));
        }
        for (Map.Entry<String, String> other : otherTitles().entrySet()) {
            Chip chip = new Chip(other.getKey(), other.getValue());
            chips.add(chip);
            addActor(chip);
        }
        fromFile = button("button-quiet", "folder", getText("NewCampaign.rules.fromFile"));
        UiKit.onChange(fromFile, this::fromFile);
        fineTune = button("button-secondary", "tune", getText("NewCampaign.rules.fineTune"));
        UiKit.onChange(fineTune, this::fineTune);
        reset = button("button-quiet", "restart", getText("NewCampaign.rules.reset"));
        UiKit.onChange(reset, this::reset);
        refresh();
        images.load(SetupImages.emblem(new File(SKULL), 48), true, List.of(texture -> skull = texture, texture -> {
        }));
        images.load(SetupImages.emblem(new File(HALF_SKULL), 48), true, List.of(texture -> halfSkull = texture,
              texture -> {
              }));
    }

    /**
     * The rule sets without a card, the user's own among them, in the order MekHQ lists them: each title with the
     * description its preset gives.
     */
    private static Map<String, String> otherTitles() {
        Map<String, String> titles = new LinkedHashMap<>();
        try {
            for (CampaignPreset preset : CampaignPreset.getCampaignPresetsMetadata()) {
                String title = preset.getTitle();
                boolean featured = false;
                for (Featured each : Featured.values()) {
                    featured |= each.title.equals(title);
                }
                if (!featured && !titles.containsKey(title)) {
                    titles.put(title, preset.getDescription());
                }
            }
        } catch (RuntimeException e) {
            LOGGER.error("Could not list the campaign presets", e);
        }
        return titles;
    }

    private UiButton button(String style, String icon, String text) {
        UiButton button = ui.button(style + UiTheme.COMPACT, icon, ui.cased("button", text), null);
        UiKit.size(button.getLabel(), UiTheme.CAPS_FONT, 12);
        addActor(button);
        return button;
    }

    /** Opens the rules chosen for the player to change, as the Fine-tune button does. */
    void fineTune() {
        if (asking) {
            return;
        }
        asking = true;
        refresh();
        String title = chosen;
        listener.fineTune(rules -> {
            asking = false;
            if (rules != null) {
                tuned.put(title, rules);
                listener.chose();
            }
            refresh();
        });
    }

    private void reset() {
        if (!asking && tuned.remove(chosen) != null) {
            listener.chose();
            refresh();
        }
    }

    private void fromFile() {
        if (asking) {
            return;
        }
        asking = true;
        refresh();
        listener.loadRules(rules -> {
            asking = false;
            if (rules != null) {
                String title = rules.getTitle() == null || rules.getTitle().isBlank()
                      ? getText("NewCampaign.rules.fromFile") : rules.getTitle();
                String unique = title;
                for (int i = 2; all().contains(unique); i++) {
                    unique = title + " (" + i + ')';
                }
                loaded.put(unique, rules);
                Chip chip = new Chip(unique, rules.getDescription());
                chips.add(chip);
                addActor(chip);
                choose(unique);
            }
            refresh();
        });
    }

    /** Shows which buttons work now, and lays the band out again for the marks and chips that came or went. */
    private void refresh() {
        fromFile.setDisabled(asking);
        fineTune.setDisabled(asking);
        reset.setDisabled(asking);
        reset.setVisible(tuned.containsKey(chosen));
        place();
    }

    /** The mark a rule set the player changed carries. */
    private Label tunedMark() {
        Label mark = ui.label(UiTheme.upper(getText("NewCampaign.rules.tuned")), "hud-caption", 10, UiTheme.MINT);
        mark.setTouchable(Touchable.disabled);
        mark.setVisible(false);
        return mark;
    }

    /**
     * The first paragraph of a preset's description, which MekHQ writes in HTML, as plain text; empty when it has
     * none.
     */
    static String blurb(@Nullable String description) {
        if (description == null) {
            return "";
        }
        String text = description.trim().replaceFirst("(?is)^(<(p|div|html|body)[^>]*>\\s*)+", "");
        String first = text.split("(?i)<br|</?p[ >]|<h\\d|<ul|<ol|\\n\\s*\\n", 2)[0];
        return first.replaceAll("<[^>]*>", "").replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
              .replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&").replaceAll("\\s+", " ").trim();
    }

    /** {@code title} without the number MekHQ sorts its own presets by. */
    private static String shown(String title) {
        return title.replaceFirst("^\\d+\\s*-\\s*", "");
    }

    /** The title of the preset chosen. */
    String chosenTitle() {
        return chosen;
    }

    /** The rules chosen when the player changed them or read them from a file; null to play the preset as it is. */
    @Nullable CampaignPreset chosenRules() {
        CampaignPreset rules = tuned.get(chosen);
        return rules != null ? rules : loaded.get(chosen);
    }

    /** The rule set chosen, as the flow's strip names it. */
    String chosenName() {
        String name = shown(chosen);
        for (Featured featured : Featured.values()) {
            if (featured.title.equals(chosen)) {
                name = getText("NewCampaign.rules." + featured.key + ".short");
            }
        }
        return tuned.containsKey(chosen) ? getFormattedText("NewCampaign.rules.tunedName", name) : name;
    }

    /** Chooses the rule set titled {@code title}, if it is offered. */
    void select(String title) {
        if (all().contains(title)) {
            choose(title);
        }
    }

    /** Chooses the next rule set offered, cards first and then chips, or the one before when {@code by} is negative. */
    void move(int by) {
        List<String> titles = all();
        int at = titles.indexOf(chosen);
        choose(titles.get(MathUtils.clamp(at + by, 0, titles.size() - 1)));
    }

    private List<String> all() {
        List<String> titles = new ArrayList<>();
        for (Featured featured : Featured.values()) {
            titles.add(featured.title);
        }
        for (Chip chip : chips) {
            titles.add(chip.title);
        }
        return titles;
    }

    private void choose(String title) {
        if (!title.equals(chosen)) {
            chosen = title;
            listener.chose();
            refresh();
        }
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
        SetupLayout.heading(heading, subtitle, height);
        float cardWidth = MathUtils.floor((width - 2 * MARGIN - GAP * (cards.size() - 1)) / cards.size());
        float top = height - CARDS_TOP;
        float othersHeight = OTHERS_TOP + CHIP_HEIGHT;
        // The pictures give up some of their height when the screen is too short for the cards at full size
        float content = 0;
        for (Card card : cards) {
            content = Math.max(content, card.measure(cardWidth));
        }
        float art = MathUtils.clamp(top - othersHeight - FOOT - content, ART_LEAST, ART_MOST);
        float cardHeight = MathUtils.round(content + art);
        cardsBottom = top - cardHeight;
        for (int i = 0; i < cards.size(); i++) {
            cards.get(i).place(MARGIN + i * (cardWidth + GAP), cardsBottom, cardWidth, cardHeight, art);
        }
        others.pack();
        others.setPosition(MARGIN, MathUtils.round(cardsBottom - OTHERS_TOP + 10));
        float chipY = cardsBottom - OTHERS_TOP - CHIP_HEIGHT;
        // Changing the rules chosen sits at the band's right, level with the first row of chips
        float right = width - MARGIN;
        for (UiButton button : new UiButton[] { fineTune, reset }) {
            if (button.isVisible()) {
                // The framed button breathes a little more inside its frame than the quiet ones do
                float breath = button == fineTune ? 8 : 0;
                float buttonWidth = MathUtils.round(Math.max(button.getPrefWidth() + breath, 72));
                button.setBounds(right - buttonWidth, MathUtils.round(chipY), buttonWidth, CHIP_HEIGHT);
                right -= buttonWidth + CHIP_GAP;
            }
        }
        float rowEnd = right - CHIP_GAP;
        float chipX = MARGIN;
        float fileWidth = MathUtils.round(Math.max(fromFile.getPrefWidth(), 72));
        for (int i = 0; i <= chips.size(); i++) {
            float chipWidth = i < chips.size() ? chips.get(i).measure() : fileWidth;
            if (chipX > MARGIN && chipX + chipWidth > rowEnd) {
                chipX = MARGIN;
                chipY -= CHIP_HEIGHT + CHIP_GAP;
                rowEnd = width - MARGIN;
            }
            if (i < chips.size()) {
                chips.get(i).place(chipX, chipY, chipWidth);
            } else {
                fromFile.setBounds(MathUtils.round(chipX), MathUtils.round(chipY), chipWidth, CHIP_HEIGHT);
            }
            chipX += chipWidth + CHIP_GAP;
        }
        chipsBottom = chipY;
    }

    /**
     * Fills {@code boxes} with where the page's text and cards sit, x, y, right and top in stage units, for the map's
     * names to keep out of.
     */
    void keepOut(FloatArray boxes) {
        boxes.clear();
        float pad = 10;
        SetupLayout.keepOut(boxes, heading, subtitle);
        boxes.addAll(MARGIN - pad, chipsBottom - pad, getWidth() - MARGIN + pad, getHeight() - CARDS_TOP + pad);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        // A darker pool behind the heading, so it reads over the map's borders and names
        SetupLayout.shade(paint, batch, parentAlpha * getColor().a, heading);
        super.draw(batch, parentAlpha);
    }

    /** A featured rule set's card: its picture, its name, how hard it is and what sets it apart. */
    private final class Card extends Group {
        private final Featured featured;
        private final Label name;
        private final Label combat;
        private final Label management;
        private final Label tag;
        private final Color tagColor;
        private final Label mark;
        private final List<Label> bullets = new ArrayList<>();
        private final ClickListener click;
        Texture muted;
        Texture vivid;
        private float art = ART_MOST;
        private float lit;
        private float hover;

        Card(Featured featured) {
            this.featured = featured;
            setTransform(false);
            name = ui.label(UiTheme.upper(getText("NewCampaign.rules." + featured.key + ".name")), "hud-heading",
                  NAME_SIZE, SetupColors.SECOND);
            name.setWrap(true);
            combat = ui.label(UiTheme.upper(getText("NewCampaign.rules.combat")), "hud-caption", 10,
                  SetupColors.MUTED);
            management = ui.label(UiTheme.upper(getText("NewCampaign.rules.management")), "hud-caption", 10,
                  SetupColors.MUTED);
            tagColor = "hard".equals(featured.tag) ? UiTheme.AMBER : UiTheme.MINT;
            tag = ui.label(featured.tag == null ? "" : UiTheme.upper(getText("NewCampaign.rules." + featured.tag)),
                  "hud-caption", 10, tagColor);
            tag.setVisible(featured.tag != null);
            mark = tunedMark();
            for (Label label : new Label[] { name, combat, management, tag, mark }) {
                label.setTouchable(Touchable.disabled);
                addActor(label);
            }
            for (int i = 1; i <= 4; i++) {
                Label bullet = ui.label(getText("NewCampaign.rules." + featured.key + '.' + i), "hud-body", 14,
                      SetupColors.SECOND);
                bullet.setWrap(true);
                bullet.setTouchable(Touchable.disabled);
                bullets.add(bullet);
                addActor(bullet);
            }
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (getTapCount() > 1 && chosen.equals(featured.title)) {
                        listener.proceed();
                    } else {
                        choose(featured.title);
                    }
                }
            };
            addListener(click);
        }

        private float line() {
            return name.getStyle().font.getLineHeight() / name.getStyle().font.getScaleY() * name.getFontScaleY();
        }

        /** The height of all but the picture at {@code width} across, the name kept two lines high. */
        float measure(float width) {
            float textWidth = width - 2 * PAD;
            float height = NAME_TOP + 2 * line() + ROWS_TOP + 2 * ROW + ROW_GAP + 2 * RULE_GAP + BOTTOM;
            for (Label bullet : bullets) {
                bullet.setWidth(textWidth - BULLET_TEXT);
                height += bullet.getPrefHeight();
            }
            return height + BULLET_GAP * (bullets.size() - 1);
        }

        void place(float x, float y, float width, float height, float artHeight) {
            setBounds(MathUtils.round(x), MathUtils.round(y), width, height);
            art = artHeight;
            float textWidth = width - 2 * PAD;
            name.setWidth(textWidth);
            name.setHeight(name.getPrefHeight());
            float top = height - art - NAME_TOP;
            name.setPosition(PAD, MathUtils.round(top - name.getHeight()));
            top -= 2 * line() + ROWS_TOP;
            combat.pack();
            combat.setPosition(PAD, MathUtils.round(top - (ROW + combat.getHeight()) / 2));
            top -= ROW + ROW_GAP;
            management.pack();
            management.setPosition(PAD, MathUtils.round(top - (ROW + management.getHeight()) / 2));
            top -= ROW + 2 * RULE_GAP;
            for (Label bullet : bullets) {
                bullet.setWidth(textWidth - BULLET_TEXT);
                bullet.setHeight(bullet.getPrefHeight());
                bullet.setPosition(PAD + BULLET_TEXT, MathUtils.round(top - bullet.getHeight()));
                top -= bullet.getHeight() + BULLET_GAP;
            }
            tag.pack();
            tag.setPosition(PAD + 8, MathUtils.round(height - 14 - TAG_HEIGHT + (TAG_HEIGHT - tag.getHeight()) / 2));
            mark.pack();
            mark.setPosition(MathUtils.round(width - PAD - 8 - mark.getWidth()),
                  MathUtils.round(height - 14 - TAG_HEIGHT + (TAG_HEIGHT - mark.getHeight()) / 2));
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            lit = SetupColors.ease(lit, chosen.equals(featured.title) ? 1 : 0, delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            mark.setVisible(tuned.containsKey(featured.title));
            float shine = Math.max(lit, hover);
            name.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, shine));
            for (Label bullet : bullets) {
                bullet.setColor(SetupColors.mix(SetupColors.MUTED, SetupColors.SECOND, shine));
            }
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            float shine = Math.max(lit, hover);
            float artY = y + height - art;
            paint.rect(batch, SetupColors.mix(SetupColors.PANEL, CARD_HOVER, shine), parentAlpha, x, y, width,
                  height);
            if (muted != null && vivid != null) {
                paint.cover(batch, muted, parentAlpha, x, artY, width, art);
                paint.cover(batch, vivid, parentAlpha * Math.max(lit, hover * 0.35f), x, artY, width, art);
            }
            paint.fade(batch, SetupColors.PANEL, parentAlpha, x, artY, width, 64, true);
            if (tag.isVisible()) {
                float tagX = x + PAD;
                float tagY = y + height - 14 - TAG_HEIGHT;
                float tagWidth = tag.getWidth() + 16;
                paint.rect(batch, SetupColors.TAG, parentAlpha, tagX, tagY, tagWidth, TAG_HEIGHT);
                paint.frame(batch, tagColor, parentAlpha, tagX, tagY, tagWidth, TAG_HEIGHT, 1);
            }
            if (mark.isVisible()) {
                float markWidth = mark.getWidth() + 16;
                float markX = x + width - PAD - markWidth;
                float markY = y + height - 14 - TAG_HEIGHT;
                paint.rect(batch, SetupColors.TAG, parentAlpha, markX, markY, markWidth, TAG_HEIGHT);
                paint.frame(batch, UiTheme.MINT, parentAlpha, markX, markY, markWidth, TAG_HEIGHT, 1);
            }
            float right = x + width - PAD - SCALE_WIDTH;
            float combatY = y + combat.getY() + combat.getHeight() / 2 - SKULL_SIZE / 2;
            for (int i = 0; i < SCALE; i++) {
                float sx = right + i * (SKULL_SIZE + SKULL_GAP);
                if (skull != null) {
                    paint.image(batch, skull, SetupColors.INVERSE, parentAlpha * 0.14f, sx, combatY, SKULL_SIZE,
                          SKULL_SIZE);
                    Texture shown = featured.combat >= i + 1 ? skull : featured.combat > i ? halfSkull : null;
                    if (shown != null) {
                        paint.image(batch, shown, UiTheme.CORAL, parentAlpha * (0.75f + 0.25f * shine), sx,
                              combatY, SKULL_SIZE, SKULL_SIZE);
                    }
                }
            }
            float barY = MathUtils.round(y + management.getY() + management.getHeight() / 2 - BAR_HEIGHT / 2);
            float segment = (SCALE_WIDTH - (SCALE - 1) * SKULL_GAP) / SCALE;
            for (int i = 0; i < SCALE; i++) {
                boolean full = i < featured.management;
                paint.rect(batch, full ? UiTheme.MINT : SetupColors.INVERSE, parentAlpha * (full ? 0.6f + 0.4f
                      * shine : 0.12f), right + i * (segment + SKULL_GAP), barY, segment, BAR_HEIGHT);
            }
            float ruleY = y + management.getY() - (ROW - management.getHeight()) / 2 - RULE_GAP;
            paint.rect(batch, SetupColors.SUBTLE, parentAlpha, x + PAD, MathUtils.round(ruleY), width - 2 * PAD, 1);
            for (Label bullet : bullets) {
                float firstLine = bullet.getStyle().font.getLineHeight() / bullet.getStyle().font.getScaleY()
                      * bullet.getFontScaleY();
                float markY = y + bullet.getY() + bullet.getHeight() - firstLine / 2 - 2.5f;
                paint.rect(batch, SetupColors.mix(SetupColors.DIM, UiTheme.MINT, lit), parentAlpha, x + PAD,
                      MathUtils.round(markY), 5, 5);
            }
            super.draw(batch, parentAlpha);
            paint.frame(batch, SetupColors.mix(SetupColors.SUBTLE, SetupColors.CONTROL, hover), parentAlpha
                  * (1 - lit), x, y, width, height, 1);
            paint.frame(batch, UiTheme.MINT, parentAlpha * lit, x, y, width, height, 2);
            paint.ticks(batch, UiTheme.MINT, parentAlpha * lit, x - 6, y - 6, width + 12, height + 12, 12, 2);
        }
    }

    /** Another rule set: its name in a frame, lit when it is chosen, and what its preset says of it on hover. */
    private final class Chip extends Group {
        final String title;
        private final Label label;
        private final Label mark;
        private final ClickListener click;
        private float lit;
        private float hover;

        Chip(String title, @Nullable String description) {
            this.title = title;
            setTransform(false);
            label = ui.label(shown(title), "hud-body", 14, SetupColors.SECOND);
            label.setTouchable(Touchable.disabled);
            addActor(label);
            mark = tunedMark();
            addActor(mark);
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (getTapCount() > 1 && chosen.equals(title)) {
                        listener.proceed();
                    } else {
                        choose(title);
                    }
                }
            };
            addListener(click);
            String about = blurb(description);
            if (!about.isEmpty()) {
                ui.tip(this).getActor().setText(about);
            }
        }

        float measure() {
            label.pack();
            mark.pack();
            mark.setVisible(tuned.containsKey(title));
            float marked = mark.isVisible() ? MARK_GAP + mark.getWidth() : 0;
            return MathUtils.round(label.getWidth() + marked + 2 * CHIP_PAD);
        }

        void place(float x, float y, float width) {
            setBounds(MathUtils.round(x), MathUtils.round(y), width, CHIP_HEIGHT);
            label.setPosition(CHIP_PAD, MathUtils.round((CHIP_HEIGHT - label.getHeight()) / 2));
            mark.setPosition(MathUtils.round(CHIP_PAD + label.getWidth() + MARK_GAP),
                  MathUtils.round((CHIP_HEIGHT - mark.getHeight()) / 2));
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            lit = SetupColors.ease(lit, chosen.equals(title) ? 1 : 0, delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            label.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, Math.max(lit, hover)));
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            paint.rect(batch, SetupColors.mix(SetupColors.PANEL, CARD_HOVER, Math.max(lit, hover)), parentAlpha, x, y,
                  width, height);
            paint.frame(batch, SetupColors.mix(SetupColors.SUBTLE, SetupColors.CONTROL, hover), parentAlpha
                  * (1 - lit), x, y, width, height, 1);
            paint.frame(batch, UiTheme.MINT, parentAlpha * lit, x, y, width, height, 1);
            super.draw(batch, parentAlpha);
        }
    }
}
