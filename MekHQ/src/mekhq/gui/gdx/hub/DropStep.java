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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.FloatArray;
import jakarta.annotation.Nullable;
import megamek.client.ui.gdx.UiButton;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiTheme;
import mekhq.gui.gdx.hub.HomeWorldChoices.World;

/**
 * The new-campaign flow's last step: the first contract. While the campaign is built, the employers hiring near the
 * starting world make their offers; the map shows the course to each target, the cards along the bottom choose one or
 * none, and the briefing beside them reads the one chosen. Holding the drop button lands the force and opens the
 * command post.
 */
final class DropStep extends Group {
    /**
     * An offer as the step shows it, every word of it worked out off the GPU thread: its operation and objective, who
     * hires and who they fight, where and for how long, its terms, who makes it and what they say, and the course to
     * its target from the starting world, empty when there is none.
     */
    record Offer(String name, String objective, String employer, int rgb, @Nullable File logo, String enemy,
          String targetId, String target, int months, String pay, int support, int transport, int salvage,
          String salvageText, int command, String commandName, int difficulty, String assessment, String threat,
          String speaker, String speakerPost, @Nullable File portrait, String says, List<String> course, int jumps,
          int days) {
        Offer {
            course = List.copyOf(course);
        }
    }

    /** What the step is offered once the campaign is built: the offers, and how many units and people land. */
    record Briefing(List<Offer> offers, int units, int people) {
        Briefing {
            offers = List.copyOf(offers);
        }
    }

    /** What the step asks of the screen it is on; called on the GPU thread. */
    interface Listener {
        /** Where the system {@code id} shows on the stage, into {@code out}; false when it does not show. */
        boolean locate(String id, Vector2 out);

        /** The player chose another offer, or none. */
        void chose();

        /** The player passed over every offer made, and asks for new ones. */
        void reroll();

        /** The player held the drop button down to its end. */
        void begin();
    }

    /** The offers the employers make, and the card that lands free after them. */
    static final int SLOTS = 4;
    private static final int FREE = SLOTS - 1;
    private static final float MARGIN = SetupLayout.MARGIN;
    /** The briefing's top below the stage's top, level with the heading's. */
    private static final float SIDE_TOP = 92;
    private static final float GAP = 16;
    private static final float PAD = 18;
    private static final float CARD_GAP = 10;
    private static final float CARD_HEIGHT = 160;
    private static final float CARD_PAD = 14;
    private static final float CARD_EMBLEM = 40;
    /** The open band the map frames the courses in, kept clear of the heading above and the cards below. */
    private static final float BAND_TOP = 190;
    /** The height over the stage's top the marks' words keep under, clear of the steps. */
    private static final float ROOM_TOP = 80;
    private static final float BAND_ABOVE_CARDS = 36;
    private static final float CAPTION_ROW = 24;
    private static final float PORTRAIT_WIDTH = 64;
    private static final float PORTRAIT_HEIGHT = 80;
    private static final float LOGO = 52;
    private static final float TERM_ROW = 22;
    private static final float TERM_BARS = 96;
    private static final float TERM_BAR_WIDTH = 120;
    private static final int BAR_SEGMENTS = 5;
    private static final int COMMAND_SEGMENTS = 4;
    private static final float SWITCH_ROW = 28;
    private static final float BUTTON_HEIGHT = 64;
    private static final float REROLL_HEIGHT = 34;
    /** The new offers button's gap over the cards. */
    private static final float REROLL_ABOVE = 8;
    private static final float SECTION_LEAST = 10;
    private static final float SECTION_MOST = 26;
    /** How long the drop button is held down before the force drops, and how fast it lets go when released. */
    private static final float HOLD = 0.9f;
    private static final float LET_GO = 3;
    /** How fast the chosen course's dashes march toward its target, in units a second. */
    private static final float MARCH = 18;
    private static final float RUN = 1.4f;
    private static final float RUNNER = 64;
    private static final Color INK = UiTheme.tokenColor("text.onInverse");
    private static final Color CARD_HOVER = new Color(28 / 255f, 36 / 255f, 38 / 255f, 0.95f);
    private static final Color ROLL_FILL = new Color(UiTheme.MINT.r, UiTheme.MINT.g, UiTheme.MINT.b, 0.1f);
    private static final Color COURSE = new Color(0.62f, 0.68f, 0.66f, 1);
    private static final int[] WHOLE = { 0, 0, 4096, 4096 };

    private final UiKit ui;
    private final SetupPaint paint;
    private final SetupImages images;
    private final Listener listener;

    // What the step is offered
    @Nullable
    private World home;
    private String company = "";
    @Nullable
    private Briefing briefing;
    private boolean failed;
    /** Counts the times the step was offered a campaign, so offers made for an earlier one are let go. */
    private int asked;

    // What the player chose
    private int chosen;
    private int hovered = -1;
    private boolean setCourse = true;
    private boolean holdingKey;
    private boolean holdingPointer;
    private float held;
    private boolean begun;
    private float time;

    // The page
    private final Label heading;
    private final Label subtitle;
    private final Rectangle sideBox = new Rectangle();
    private final Rectangle band = new Rectangle();
    private final Card[] cards = new Card[SLOTS];
    /** Each offer's employer's emblem and the speaker's portrait, once loaded. */
    private final Texture[] emblems = new Texture[SLOTS - 1];
    private final Texture[] portraits = new Texture[SLOTS - 1];
    private final Color[] tints = new Color[SLOTS - 1];

    // The briefing: the offer chosen, or landing free, or the offers still to come
    private final Label incomingCaption;
    private final Label speaker;
    private final Label speakerPost;
    private final Label says;
    private final Label operationCaption;
    private final Label operation;
    /** The operation's name a size down, for a name too long for the briefing at the full size. */
    private final Label narrowOperation;
    private final Label operationLine;
    private final Label against;
    private final Label termsCaption;
    private final Label[] termNames = new Label[6];
    private final Label pay;
    private final Label supportValue;
    private final Label transportValue;
    private final Label salvageValue;
    private final Label commandValue;
    private final Label threatValue;
    private final Label threatDetail;
    private final Label courseCaption;
    private final Label courseFrom;
    private final Label courseTo;
    private final Label courseDays;
    private final Label noCourse;
    private final Switch courseSwitch;
    private final Label freeCaption;
    private final Label freeTitle;
    private final Label freeText;
    private final Label waitText;
    private final Label manifest;
    private final DropButton button;
    private final UiButton reroll;
    private final Label status;
    /** Where the briefing's statement may run, the room left for it once the rest is laid out. */
    private float saysWidth;
    private float saysRoom;
    /** The dividers between the briefing's sections, as heights above the briefing's bottom. */
    private final FloatArray dividers = new FloatArray();

    // The map's marks: the starting world, and each target with the course to it
    private final Map<String, Pin> pins = new LinkedHashMap<>();
    /** The boxes the marks and their words take, as {@link #arrange} sets the words: left, bottom, right, top. */
    private final FloatArray taken = new FloatArray();
    /** The legs of the courses on the stage, as {@link #arrange} keeps the words off them: from x, y, to x, y. */
    private final FloatArray legs = new FloatArray();
    private final Rectangle spot = new Rectangle();
    /** The open map the marks' words may stand in: under the steps, over the cards and beside the briefing. */
    private final Rectangle room = new Rectangle();
    @Nullable
    private Pin homePin;
    private final Vector2 from = new Vector2();
    private final Vector2 to = new Vector2();

    DropStep(UiKit ui, SetupPaint paint, SetupImages images, Listener listener) {
        this.ui = ui;
        this.paint = paint;
        this.images = images;
        this.listener = listener;
        setTransform(false);
        heading = label(UiTheme.upper(getText("NewCampaign.drop.heading")), "hud-heading", 40, UiTheme.TEXT);
        subtitle = label("", "hud-body", 16, SetupColors.SECOND);

        incomingCaption = caption("NewCampaign.drop.incoming");
        speaker = label("", "hud-body", 16, UiTheme.TEXT);
        speaker.setEllipsis(true);
        speakerPost = label("", "hud-body", 13, SetupColors.MUTED);
        speakerPost.setEllipsis(true);
        says = label("", "hud-body", 14, SetupColors.SECOND);
        says.setWrap(true);
        operationCaption = caption("NewCampaign.drop.operation");
        operation = label("", "hud-heading", 28, UiTheme.TEXT);
        operation.setEllipsis(true);
        narrowOperation = label("", "hud-heading", 22, UiTheme.TEXT);
        narrowOperation.setEllipsis(true);
        operationLine = label("", "hud-body", 14, SetupColors.SECOND);
        operationLine.setEllipsis(true);
        against = label("", "hud-body", 13, SetupColors.MUTED);
        against.setEllipsis(true);
        termsCaption = caption("NewCampaign.drop.terms");
        String[] terms = { "pay", "support", "transport", "salvage", "command", "threat" };
        for (int i = 0; i < terms.length; i++) {
            termNames[i] = label(getText("NewCampaign.drop." + terms[i]), "hud-body", 14, SetupColors.SECOND);
        }
        pay = label("", "hud-body", 14, UiTheme.TEXT);
        supportValue = value();
        transportValue = value();
        salvageValue = value();
        commandValue = value();
        threatValue = label("", "hud-body", 14, UiTheme.TEXT);
        threatDetail = value();
        courseCaption = caption("NewCampaign.drop.course");
        courseFrom = label("", "hud-body", 14, UiTheme.TEXT);
        courseTo = label("", "hud-body", 14, UiTheme.TEXT);
        courseDays = label("", "hud-medium", 14, UiTheme.MINT);
        noCourse = label(getText("NewCampaign.drop.noCourse"), "hud-body", 13, SetupColors.MUTED);
        courseSwitch = new Switch();
        addActor(courseSwitch);
        freeCaption = caption("NewCampaign.drop.noContract");
        freeTitle = label(UiTheme.upper(getText("NewCampaign.drop.landFree")), "hud-heading", 28, UiTheme.TEXT);
        freeText = label("", "hud-body", 14, SetupColors.SECOND);
        freeText.setWrap(true);
        waitText = label(getText("NewCampaign.drop.rolling"), "hud-body", 14, SetupColors.SECOND);
        waitText.setWrap(true);
        manifest = label("", "hud-body", 12, SetupColors.MUTED);
        manifest.setEllipsis(true);
        button = new DropButton();
        addActor(button);
        reroll = ui.button("button-secondary" + UiTheme.COMPACT, "die", ui.cased("button",
              getText("NewCampaign.drop.reroll")), null);
        UiKit.size(reroll.getLabel(), UiTheme.CAPS_FONT, 12);
        UiKit.onChange(reroll, () -> {
            if (rerollable()) {
                listener.reroll();
            }
        });
        addActor(reroll);
        status = label("", "hud-body", 13, SetupColors.DANGER);
        status.setWrap(true);
        for (int i = 0; i < SLOTS; i++) {
            cards[i] = new Card(i);
            addActor(cards[i]);
        }
        refresh();
    }

    private Label label(String text, String font, float size, Color color) {
        Label label = ui.label(text, font, size, color);
        label.setTouchable(Touchable.disabled);
        addActor(label);
        return label;
    }

    private Label caption(String key) {
        return label(UiTheme.upper(getText(key)), "hud-caption", 11, SetupColors.MUTED);
    }

    private Label value() {
        Label label = label("", "hud-body", 13, SetupColors.MUTED);
        label.setEllipsis(true);
        return label;
    }

    /**
     * Offers the step a campaign being built: it lands on {@code world} as {@code name}. Its offers are still to come;
     * returns what to hand {@link #offered} with them.
     */
    int offer(World world, String name) {
        asked++;
        home = world;
        company = name;
        briefing = null;
        failed = false;
        chosen = 0;
        held = 0;
        begun = false;
        status.setText("");
        waitText.setText(getText("NewCampaign.drop.rolling"));
        for (int i = 0; i < emblems.length; i++) {
            release(emblems, i);
            release(portraits, i);
        }
        for (Pin pin : pins.values()) {
            pin.remove();
        }
        pins.clear();
        if (homePin != null) {
            homePin.remove();
        }
        homePin = new Pin(world.id(), world.name(), getText("NewCampaign.drop.landHere"), -1);
        addActor(homePin);
        freeText.setText(getFormattedText("NewCampaign.drop.landFree.text", world.name()));
        refresh();
        place();
        return asked;
    }

    /**
     * Asks again for the offers on the campaign offered last, the ones made passed over; returns what to hand
     * {@link #offered} with the new ones.
     */
    int reoffer() {
        int token = offer(Objects.requireNonNull(home), company);
        waitText.setText(getText("NewCampaign.drop.rerolling"));
        return token;
    }

    private void release(Texture[] textures, int i) {
        if (textures[i] != null) {
            images.release(textures[i]);
            textures[i] = null;
        }
    }

    /**
     * Shows the offers made for the campaign {@code token} names, unless another was offered since; null when they
     * could not be rolled.
     */
    void offered(int token, @Nullable Briefing made) {
        if (token != asked || home == null) {
            return;
        }
        briefing = made;
        failed = made == null;
        List<Offer> offers = offers();
        chosen = offers.isEmpty() ? FREE : 0;
        for (int i = 0; i < offers.size() && i < emblems.length; i++) {
            Offer offer = offers.get(i);
            int slot = i;
            Color tint = new Color((offer.rgb() << 8) | 0xFF).lerp(SetupColors.INVERSE, 0.35f);
            tints[i] = tint;
            if (offer.logo() != null) {
                images.load(SetupImages.emblem(offer.logo(), 96), true, List.of(texture -> {
                    if (token == asked) {
                        emblems[slot] = texture;
                    } else {
                        images.release(texture);
                    }
                }, images::release));
            }
            if (offer.portrait() != null) {
                images.load(SetupImages.cover(offer.portrait(), WHOLE, 0.5f, 0.25f, 128, 160, new float[] { 1, 1 }),
                      true, List.of(texture -> {
                          if (token == asked) {
                              portraits[slot] = texture;
                          } else {
                              images.release(texture);
                          }
                      }));
            }
            if (!offer.course().isEmpty() && !offer.targetId().equals(home.id())
                      && !pins.containsKey(offer.targetId())) {
                Pin pin = new Pin(offer.targetId(), offer.target(), getFormattedText("NewCampaign.drop.route",
                      offer.jumps(), offer.days()), i);
                pins.put(offer.targetId(), pin);
                addActorBefore(cards[0], pin);
            }
        }
        if (made != null) {
            manifest.setText(getFormattedText("NewCampaign.drop.manifest", company, made.units(), made.people()));
        }
        if (made != null && offers.isEmpty()) {
            freeText.setText(getFormattedText("NewCampaign.drop.noOffers", home.name()));
        } else if (failed) {
            freeText.setText(getText("NewCampaign.drop.failed"));
        }
        refresh();
        place();
        listener.chose();
    }

    private List<Offer> offers() {
        return briefing == null ? List.of() : briefing.offers().subList(0, Math.min(FREE, briefing.offers().size()));
    }

    /** Whether the player may pass over the offers made for new ones: they have come, and the force has not dropped. */
    private boolean rerollable() {
        return briefing != null && !begun;
    }

    /** Whether the offers have come, or could not be rolled. */
    boolean ready() {
        return briefing != null || failed;
    }

    /** Whether the offers are shown and nothing on the page moves. */
    boolean idle() {
        return ready() && images.idle() && !hasActions();
    }

    /** The offer chosen, as the index of the offers made; -1 to land free. */
    int chosenOffer() {
        return chosen < offers().size() ? chosen : -1;
    }

    /** Whether the force sets off for the chosen offer's target as soon as it lands. */
    boolean setCourse() {
        Offer offer = chosen();
        return setCourse && offer != null && !offer.course().isEmpty() && !onSite(offer);
    }

    private @Nullable Offer chosen() {
        List<Offer> offers = offers();
        return chosen < offers.size() ? offers.get(chosen) : null;
    }

    /** The choice made, as the steps along the top show it. */
    String name() {
        if (!ready()) {
            return getText("NewCampaign.drop.waiting");
        }
        Offer offer = chosen();
        return offer == null ? getText("NewCampaign.drop.landFree") : offer.name();
    }

    /** The systems the map frames: the starting world, each target and every system on the way to one. */
    List<String> framed() {
        Set<String> ids = new LinkedHashSet<>();
        if (home != null) {
            ids.add(home.id());
        }
        for (Offer offer : offers()) {
            ids.addAll(offer.course());
        }
        return List.copyOf(ids);
    }

    /** The systems the page names itself, for the map to leave unnamed. */
    Set<String> marked() {
        Set<String> ids = new LinkedHashSet<>(pins.keySet());
        if (homePin != null) {
            ids.add(homePin.id);
        }
        return ids;
    }

    /** The open band of the stage the map frames the courses in. */
    Rectangle band() {
        return band;
    }

    /** Chooses the offer {@code by} cards along from the one chosen, past the empty ones. */
    void move(int by) {
        if (!ready() || begun) {
            return;
        }
        int at = chosen;
        for (int i = 0; i < SLOTS; i++) {
            at = (at + by + SLOTS) % SLOTS;
            if (choosable(at)) {
                choose(at);
                return;
            }
        }
    }

    private boolean choosable(int slot) {
        return ready() && (slot == FREE || slot < offers().size());
    }

    private void choose(int slot) {
        if (!choosable(slot) || begun || slot == chosen) {
            return;
        }
        chosen = slot;
        refresh();
        place();
        listener.chose();
    }

    /** Holds the drop button down from the keyboard, or lets it go. */
    void hold(boolean down) {
        holdingKey = down;
    }

    /** Says {@code text} under the drop button, in {@code color}; and lets the button be held again. */
    void status(String text, Color color) {
        status.setText(text);
        status.setColor(color);
        begun = false;
        held = 0;
        place();
    }

    /** Fills the briefing for the offer chosen, landing free, or the offers still to come. */
    private void refresh() {
        Offer offer = chosen();
        boolean waiting = !ready();
        boolean free = !waiting && offer == null;
        for (Label label : new Label[] { incomingCaption, speaker, speakerPost, says, operationCaption, operation,
                                         operationLine, against, termsCaption, pay, supportValue, transportValue,
                                         salvageValue, commandValue, threatValue, threatDetail, courseCaption,
                                         courseFrom, courseTo, courseDays }) {
            label.setVisible(offer != null);
        }
        for (Label label : termNames) {
            label.setVisible(offer != null);
        }
        freeCaption.setVisible(free);
        freeTitle.setVisible(free);
        freeText.setVisible(free);
        waitText.setVisible(waiting);
        incomingCaption.setVisible(offer != null || waiting);
        incomingCaption.setText(UiTheme.upper(getText(waiting ? "NewCampaign.drop.incomingAll"
              : "NewCampaign.drop.incoming")));
        manifest.setVisible(briefing != null);
        reroll.setDisabled(!rerollable());
        boolean courseKnown = offer != null && !offer.course().isEmpty();
        boolean here = offer != null && onSite(offer);
        noCourse.setVisible(offer != null && !courseKnown);
        courseSwitch.setVisible(courseKnown && !here);
        courseFrom.setVisible(courseKnown);
        courseTo.setVisible(courseKnown && !here);
        courseDays.setVisible(courseKnown);
        if (offer == null) {
            return;
        }
        speaker.setText(offer.speaker());
        speakerPost.setText(offer.speakerPost());
        operation.setText(UiTheme.upper(offer.name()));
        operationLine.setText(getFormattedText("NewCampaign.drop.operationLine", offer.objective(), offer.target(),
              offer.months()));
        against.setText(offer.enemy());
        pay.setText(getFormattedText("NewCampaign.drop.payValue", offer.pay()));
        supportValue.setText(getFormattedText("NewCampaign.drop.percent", offer.support()));
        transportValue.setText(getFormattedText("NewCampaign.drop.percent", offer.transport()));
        salvageValue.setText(offer.salvageText());
        commandValue.setText(offer.commandName());
        threatValue.setText(offer.assessment());
        threatValue.setColor(severity(offer.difficulty()));
        threatDetail.setText(offer.threat());
        courseFrom.setText(here ? offer.target() : home == null ? "" : home.name());
        courseTo.setText(offer.target());
        courseDays.setText(UiTheme.upper(here ? getText("NewCampaign.drop.onSite")
              : getFormattedText("NewCampaign.drop.days", offer.days())));
    }

    /** Whether {@code offer}'s target is the world the force lands on. */
    private boolean onSite(Offer offer) {
        return home != null && offer.targetId().equals(home.id());
    }

    /** The colour the market reads a fight's difficulty in, from one to ten. */
    private static Color severity(int difficulty) {
        if (difficulty <= 3) {
            return UiTheme.MINT;
        }
        if (difficulty <= 5) {
            return UiTheme.TEXT;
        }
        return difficulty <= 7 ? UiTheme.AMBER : UiTheme.CORAL;
    }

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
        float side = MathUtils.round(MathUtils.clamp(width * 0.27f, 360, 420));
        sideBox.set(width - MARGIN - side, MARGIN, side, height - SIDE_TOP - MARGIN);
        float cardsRight = sideBox.x - GAP;
        float cardWidth = MathUtils.floor((cardsRight - MARGIN - (SLOTS - 1) * CARD_GAP) / SLOTS);
        for (int i = 0; i < SLOTS; i++) {
            cards[i].place(MARGIN + i * (cardWidth + CARD_GAP), MARGIN, cardWidth, CARD_HEIGHT);
        }
        float offersRight = MARGIN + FREE * (cardWidth + CARD_GAP) - CARD_GAP;
        float rerollWidth = MathUtils.ceil(reroll.getPrefWidth());
        reroll.setBounds(offersRight - rerollWidth, MARGIN + CARD_HEIGHT + REROLL_ABOVE, rerollWidth, REROLL_HEIGHT);
        float bandBottom = MARGIN + CARD_HEIGHT + BAND_ABOVE_CARDS;
        band.set(MARGIN, bandBottom, cardsRight - MARGIN, Math.max(80, height - BAND_TOP - bandBottom));
        float roomBottom = MARGIN + CARD_HEIGHT + 10;
        room.set(MARGIN, roomBottom, cardsRight - 6 - MARGIN, Math.max(80, height - ROOM_TOP - roomBottom));
        placeSide();
    }

    private void placeSide() {
        float x = sideBox.x + PAD;
        float inner = sideBox.width - 2 * PAD;
        float top = sideBox.y + sideBox.height - PAD;
        float bottom = sideBox.y + PAD;
        dividers.clear();

        // The drop button and the manifest over it keep the briefing's bottom
        button.setBounds(x, bottom, inner, BUTTON_HEIGHT);
        status.setWidth(inner);
        status.setHeight(status.getPrefHeight());
        status.setPosition(x, MathUtils.round(bottom + BUTTON_HEIGHT + 6));
        float manifestY = bottom + BUTTON_HEIGHT + 10 + (status.getText().length() > 0 ? status.getHeight() + 4 : 0);
        manifest.pack();
        manifest.setWidth(Math.min(manifest.getPrefWidth(), inner));
        manifest.setPosition(x, MathUtils.round(manifestY));
        float floor = manifestY + manifest.getPrefHeight();

        incomingCaption.pack();
        incomingCaption.setPosition(x, MathUtils.round(top - incomingCaption.getHeight()));
        float y = top - CAPTION_ROW;
        // Landing free, or waiting for the offers, the briefing is a few words under its caption
        freeCaption.pack();
        freeCaption.setPosition(x, MathUtils.round(top - freeCaption.getHeight()));
        freeTitle.pack();
        freeTitle.setPosition(x, MathUtils.round(y - freeTitle.getHeight()));
        freeText.setWidth(inner);
        freeText.setHeight(freeText.getPrefHeight());
        freeText.setPosition(x, MathUtils.round(y - freeTitle.getHeight() - 10 - freeText.getHeight()));
        waitText.setWidth(inner);
        waitText.setHeight(waitText.getPrefHeight());
        waitText.setPosition(x, MathUtils.round(y - 22 - waitText.getHeight()));

        // The speaker beside their portrait, and what they say under it
        float textX = x + PORTRAIT_WIDTH + 14;
        speaker.pack();
        speaker.setWidth(Math.min(speaker.getPrefWidth(), x + inner - textX));
        speaker.setPosition(textX, MathUtils.round(y - 4 - speaker.getHeight()));
        speakerPost.pack();
        speakerPost.setWidth(Math.min(speakerPost.getPrefWidth(), x + inner - textX));
        speakerPost.setPosition(textX, MathUtils.round(speaker.getY() - 2 - speakerPost.getHeight()));
        y -= PORTRAIT_HEIGHT + 12;
        float saysTop = y;

        // What sits under the statement, from the course up, takes its height first; the statement the rest
        operation.pack();
        operationLine.pack();
        against.pack();
        operationCaption.pack();
        termsCaption.pack();
        courseCaption.pack();
        float operationHeight = operationCaption.getHeight() + 4 + operation.getHeight() + 2
              + operationLine.getHeight() + 2 + against.getHeight();
        float termsHeight = CAPTION_ROW + termNames.length * TERM_ROW;
        float courseHeight = CAPTION_ROW + TERM_ROW + SWITCH_ROW;
        float fixed = operationHeight + termsHeight + courseHeight;
        float room = saysTop - floor - fixed;
        float lineHeight = says.getStyle().font.getLineHeight() * says.getFontScaleY();
        float wanted = 0;
        for (Offer offer : offers()) {
            says.setText(offer.says());
            says.setWidth(inner);
            wanted = Math.max(wanted, says.getPrefHeight());
        }
        // The gaps around the sections keep at least their least; the statement goes no taller than its longest
        saysRoom = MathUtils.clamp(room - 4 * SECTION_LEAST, 0, wanted);
        if (saysRoom < 2 * lineHeight) {
            saysRoom = 0;
        }
        saysWidth = inner;
        float gap = MathUtils.clamp((room - saysRoom) / 4, SECTION_LEAST, SECTION_MOST);
        Offer offer = chosen();
        fit(says, offer == null ? "" : offer.says(), inner, saysRoom);
        says.setPosition(x, MathUtils.round(saysTop - says.getHeight()));
        y = saysTop - saysRoom - gap;
        dividers.add(y + gap / 2);

        operationCaption.setPosition(x, MathUtils.round(y - operationCaption.getHeight()));
        y -= operationCaption.getHeight() + 4;
        operation.setWidth(Math.min(operation.getPrefWidth(), inner - LOGO - 10));
        operation.setPosition(x, MathUtils.round(y - operation.getHeight()));
        narrowOperation.setText(operation.getText());
        narrowOperation.pack();
        narrowOperation.setWidth(Math.min(narrowOperation.getPrefWidth(), inner - LOGO - 10));
        narrowOperation.setPosition(x,
              MathUtils.round(operation.getY() + (operation.getHeight() - narrowOperation.getHeight()) / 2));
        boolean fits = operation.getPrefWidth() <= inner - LOGO - 10;
        boolean named = chosen() != null;
        operation.setVisible(named && fits);
        narrowOperation.setVisible(named && !fits);
        y -= operation.getHeight() + 2;
        operationLine.setWidth(Math.min(operationLine.getPrefWidth(), inner));
        operationLine.setPosition(x, MathUtils.round(y - operationLine.getHeight()));
        y -= operationLine.getHeight() + 2;
        against.setWidth(Math.min(against.getPrefWidth(), inner));
        against.setPosition(x, MathUtils.round(y - against.getHeight()));
        y -= against.getHeight() + gap;
        dividers.add(y + gap / 2);

        termsCaption.setPosition(x, MathUtils.round(y - termsCaption.getHeight()));
        y -= CAPTION_ROW;
        Label[] values = { pay, supportValue, transportValue, salvageValue, commandValue, threatDetail };
        float valueX = TERM_BARS + TERM_BAR_WIDTH + 14;
        for (int i = 0; i < termNames.length; i++) {
            float rowY = y - (i + 1) * TERM_ROW;
            Label name = termNames[i];
            name.pack();
            name.setPosition(x, MathUtils.round(rowY + (TERM_ROW - name.getHeight()) / 2));
            Label value = values[i];
            value.pack();
            // The pay and the threat's word stand where the others' bars do
            float at = i == 0 ? TERM_BARS : valueX;
            value.setWidth(Math.min(value.getPrefWidth(), inner - at));
            value.setPosition(x + at, MathUtils.round(rowY + (TERM_ROW - value.getHeight()) / 2));
        }
        threatValue.pack();
        threatValue.setPosition(x + TERM_BARS,
              MathUtils.round(y - 6 * TERM_ROW + (TERM_ROW - threatValue.getHeight()) / 2));
        threatDetail.setWidth(Math.min(threatDetail.getPrefWidth(),
              inner - Math.max(valueX, TERM_BARS + threatValue.getWidth() + 12)));
        threatDetail.setX(x + Math.max(valueX, TERM_BARS + threatValue.getWidth() + 12));
        y -= termNames.length * TERM_ROW + gap;
        dividers.add(y + gap / 2);

        courseCaption.setPosition(x, MathUtils.round(y - courseCaption.getHeight()));
        y -= CAPTION_ROW;
        courseFrom.pack();
        courseTo.pack();
        courseDays.pack();
        float rowY = y - TERM_ROW;
        courseFrom.setPosition(x, MathUtils.round(rowY + (TERM_ROW - courseFrom.getHeight()) / 2));
        float arrowRoom = courseFrom.isVisible() ? courseFrom.getWidth() + 44 : 0;
        courseTo.setWidth(Math.min(courseTo.getPrefWidth(), inner - arrowRoom - courseDays.getWidth() - 12));
        courseTo.setEllipsis(true);
        courseTo.setPosition(x + arrowRoom, MathUtils.round(rowY + (TERM_ROW - courseTo.getHeight()) / 2));
        courseDays.setPosition(MathUtils.round(x + inner - courseDays.getWidth()),
              MathUtils.round(rowY + (TERM_ROW - courseDays.getHeight()) / 2));
        noCourse.pack();
        noCourse.setPosition(x, MathUtils.round(rowY - SWITCH_ROW + (SWITCH_ROW - noCourse.getHeight()) / 2));
        courseSwitch.setBounds(x, rowY - SWITCH_ROW, inner, SWITCH_ROW);
    }

    /**
     * Sets {@code label} to as much of {@code text} as fits {@code width} across and {@code height} high, cut at a
     * word with an ellipsis when it runs over; nothing when not a line fits.
     */
    private static void fit(Label label, String text, float width, float height) {
        label.setWidth(width);
        label.setText(text);
        if (label.getPrefHeight() > height) {
            String[] words = text.split(" ");
            int least = 0;
            int most = words.length - 1;
            while (least < most) {
                int middle = (least + most + 1) / 2;
                label.setText(String.join(" ", List.of(words).subList(0, middle)) + "...");
                if (label.getPrefHeight() <= height) {
                    least = middle;
                } else {
                    most = middle - 1;
                }
            }
            label.setText(least == 0 ? "" : String.join(" ", List.of(words).subList(0, least)) + "...");
        }
        label.setHeight(label.getText().length() == 0 ? 0 : label.getPrefHeight());
    }

    /** Sets {@code boxes} to what the map's names keep out of: the heading, the briefing, the cards and the marks. */
    void keepOut(FloatArray boxes) {
        boxes.clear();
        float pad = 10;
        SetupLayout.keepOut(boxes, heading, subtitle);
        boxes.addAll(sideBox.x - pad, sideBox.y - pad, sideBox.x + sideBox.width + pad,
              sideBox.y + sideBox.height + pad);
        boxes.addAll(MARGIN - pad, MARGIN - pad, sideBox.x, MARGIN + CARD_HEIGHT + pad);
        boxes.addAll(reroll.getX() - pad, reroll.getY() - pad, reroll.getRight() + pad, reroll.getTop() + pad);
        for (Pin pin : pins.values()) {
            pin.keepOut(boxes);
        }
        if (homePin != null) {
            homePin.keepOut(boxes);
        }
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        time += delta;
        boolean holding = (holdingKey || holdingPointer) && button.enabled();
        if (!begun) {
            held = holding ? Math.min(1, held + delta / HOLD) : Math.max(0, held - delta * LET_GO);
            if (held >= 1) {
                begun = true;
                listener.begin();
            }
        }
        for (Pin pin : pins.values()) {
            pin.follow();
        }
        if (homePin != null) {
            homePin.follow();
        }
        arrange();
    }

    /** Sets each mark's words where they cover the least, the starting world's first and the chosen target's next. */
    private void arrange() {
        taken.clear();
        legs.clear();
        for (Offer offer : offers()) {
            List<String> course = offer.course();
            for (int s = 1; s < course.size(); s++) {
                if (listener.locate(course.get(s - 1), from) && listener.locate(course.get(s), to)) {
                    legs.addAll(from.x, from.y, to.x, to.y);
                }
            }
        }
        List<Pin> order = new ArrayList<>();
        if (homePin != null) {
            order.add(homePin);
        }
        for (Pin pin : pins.values()) {
            if (pin.lit()) {
                order.add(pin);
            }
        }
        for (Pin pin : pins.values()) {
            if (!pin.lit()) {
                order.add(pin);
            }
        }
        for (Pin pin : order) {
            if (pin.isVisible()) {
                float x = pin.getX() + Pin.SIZE / 2;
                float y = pin.getY() + Pin.SIZE / 2;
                taken.addAll(x - 10, y - 10, x + 10, y + 10);
            }
        }
        taken.addAll(heading.getX() - 8, heading.getY() - 8, heading.getRight() + 8, heading.getTop() + 8);
        taken.addAll(reroll.getX() - 8, reroll.getY() - 8, reroll.getRight() + 8, reroll.getTop() + 8);
        for (Pin pin : order) {
            pin.arrange(taken, legs);
        }
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        float alpha = parentAlpha * getColor().a;
        SetupLayout.shade(paint, batch, alpha, heading);
        drawCourses(batch, alpha);
        paint.rect(batch, SetupColors.PANEL, alpha, sideBox.x, sideBox.y, sideBox.width, sideBox.height);
        paint.frame(batch, SetupColors.SUBTLE, alpha, sideBox.x, sideBox.y, sideBox.width, sideBox.height, 1);
        drawBriefing(batch, alpha);
        super.draw(batch, parentAlpha);
    }

    /** Draws each offer's course over the map, the one chosen marching toward its target and its stops ringed. */
    private void drawCourses(Batch batch, float alpha) {
        List<Offer> offers = offers();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < offers.size(); i++) {
                boolean lit = i == chosen;
                // The chosen course is drawn last, over the rest
                if (lit != (pass == 1)) {
                    continue;
                }
                List<String> course = offers.get(i).course();
                float shown = lit ? 1 : i == hovered ? 0.7f : 0.35f;
                Color color = lit ? UiTheme.MINT : COURSE;
                float travelled = 0;
                for (int s = 1; s < course.size(); s++) {
                    if (!listener.locate(course.get(s - 1), from) || !listener.locate(course.get(s), to)) {
                        continue;
                    }
                    float length = from.dst(to);
                    // The dashes run on from leg to leg, marching toward the target on the chosen course
                    float phase = lit ? time * MARCH - travelled : -travelled;
                    paint.dashes(batch, color, alpha * shown, from.x, from.y, to.x, to.y, lit ? 2 : 1.5f, lit ? 10 : 5,
                          lit ? 6 : 6, phase);
                    travelled += length;
                    if (s < course.size() - 1) {
                        paint.dot(batch, color, alpha * shown, to.x, to.y, lit ? 8 : 6, false);
                    }
                }
            }
        }
    }

    /** Draws the briefing's portrait, emblem, dividers, bars and the arrow of its course. */
    private void drawBriefing(Batch batch, float alpha) {
        float x = sideBox.x + PAD;
        float inner = sideBox.width - 2 * PAD;
        if (!ready()) {
            float y = MathUtils.round(waitText.getY() + waitText.getHeight() + 10);
            float run = Interpolation.sine.apply((time % RUN) / RUN);
            float start = Math.max(x, x - RUNNER + (inner + RUNNER) * run);
            float end = Math.min(x + inner, x - RUNNER + (inner + RUNNER) * run + RUNNER);
            paint.rect(batch, SetupColors.SUBTLE, alpha, x, y, inner, 1);
            if (end > start) {
                paint.rect(batch, UiTheme.MINT, alpha, start, y, end - start, 1);
            }
            return;
        }
        Offer offer = chosen();
        if (offer == null) {
            return;
        }
        int slot = chosen;
        float portraitY = incomingCaption.getY() - CAPTION_ROW + incomingCaption.getHeight() - PORTRAIT_HEIGHT;
        portraitY = MathUtils.round(sideBox.y + sideBox.height - PAD - CAPTION_ROW - PORTRAIT_HEIGHT);
        paint.rect(batch, SetupColors.PLATE, alpha, x, portraitY, PORTRAIT_WIDTH, PORTRAIT_HEIGHT);
        if (portraits[slot] != null) {
            paint.cover(batch, portraits[slot], alpha, x, portraitY, PORTRAIT_WIDTH, PORTRAIT_HEIGHT);
        } else if (emblems[slot] != null) {
            // Without a portrait, the employer's emblem stands in for whoever speaks for it
            paint.image(batch, emblems[slot], tints[slot], alpha * 0.8f, x + 10, portraitY + 18, PORTRAIT_WIDTH - 20,
                  PORTRAIT_WIDTH - 20);
        }
        paint.frame(batch, SetupColors.SUBTLE, alpha, x, portraitY, PORTRAIT_WIDTH, PORTRAIT_HEIGHT, 1);
        if (says.getHeight() > 0) {
            paint.rect(batch, UiTheme.MINT, alpha * 0.6f, x - 10, says.getY() + 2, 2, says.getHeight() - 4);
        }
        if (emblems[slot] != null) {
            paint.image(batch, emblems[slot], tints[slot], alpha, x + inner - LOGO,
                  MathUtils.round(operation.getY() + operation.getHeight() - LOGO + 6), LOGO, LOGO);
        }
        for (int i = 0; i < dividers.size; i++) {
            paint.rect(batch, SetupColors.SUBTLE, alpha, x, MathUtils.round(dividers.get(i)), inner, 1);
        }
        int[] parts = { offer.support(), offer.transport(), offer.salvage() };
        for (int i = 0; i < parts.length; i++) {
            Label row = termNames[i + 1];
            drawBar(batch, alpha, x + TERM_BARS, row.getY() + row.getHeight() / 2 - 3, parts[i] / 100f * BAR_SEGMENTS,
                  BAR_SEGMENTS);
        }
        Label commandRow = termNames[4];
        drawBar(batch, alpha, x + TERM_BARS, commandRow.getY() + commandRow.getHeight() / 2 - 3, offer.command(),
              COMMAND_SEGMENTS);
        if (courseTo.isVisible()) {
            float lineY = MathUtils.round(courseFrom.getY() + courseFrom.getHeight() / 2);
            float lineX = courseFrom.getRight() + 10;
            paint.rect(batch, SetupColors.SECOND, alpha, lineX, lineY, 22, 1);
            paint.arrow(batch, SetupColors.SECOND, alpha, lineX + 24, lineY + 0.5f, 8, 0);
        }
    }

    /** Draws a bar of {@code count} segments across the terms' bar column, lit as far as {@code lit}. */
    private void drawBar(Batch batch, float alpha, float x, float y, float lit, int count) {
        float segment = (TERM_BAR_WIDTH - (count - 1) * 3) / count;
        for (int i = 0; i < count; i++) {
            float sx = MathUtils.round(x + i * (segment + 3));
            paint.rect(batch, SetupColors.CONTROL, alpha * 0.5f, sx, MathUtils.round(y), segment, 6);
            float part = MathUtils.clamp(lit - i, 0, 1);
            if (part > 0) {
                paint.rect(batch, UiTheme.MINT, alpha, sx, MathUtils.round(y), MathUtils.round(segment * part), 6);
            }
        }
    }

    void dispose() {
        for (int i = 0; i < emblems.length; i++) {
            emblems[i] = null;
            portraits[i] = null;
        }
    }

    /** One of the cards along the bottom: an offer, a slot with none, or landing free. */
    private final class Card extends Group {
        private final int slot;
        private final Label caption;
        private final Label title;
        /** The title a size down, for a name too long for the card at the full size. */
        private final Label narrowTitle;
        private final Label objective;
        private final Label target;
        private final Label months;
        private final Label assessment;
        private final Label amount;
        private final Label perMonth;
        private final ClickListener click;
        private float lit;
        private float hover;

        Card(int slot) {
            this.slot = slot;
            setTransform(false);
            caption = add("", "hud-caption", 10, SetupColors.MUTED);
            title = add("", "hud-heading", 20, UiTheme.TEXT);
            title.setEllipsis(true);
            narrowTitle = add("", "hud-heading", 16, UiTheme.TEXT);
            narrowTitle.setEllipsis(true);
            objective = add("", "hud-body", 13, SetupColors.SECOND);
            objective.setEllipsis(true);
            target = add("", "hud-body", 14, UiTheme.TEXT);
            target.setEllipsis(true);
            months = add("", "hud-body", 12, SetupColors.MUTED);
            months.setEllipsis(true);
            assessment = add("", "hud-body", 12, SetupColors.MUTED);
            amount = add("", "hud-heading", 22, UiTheme.TEXT);
            perMonth = add(UiTheme.upper(getText("NewCampaign.drop.month")), "hud-caption", 10, SetupColors.MUTED);
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    choose(slot);
                }
            };
            addListener(click);
        }

        private Label add(String text, String font, float size, Color color) {
            Label label = ui.label(text, font, size, color);
            label.setTouchable(Touchable.disabled);
            addActor(label);
            return label;
        }

        @Nullable
        Offer offer() {
            List<Offer> offers = offers();
            return slot < offers.size() ? offers.get(slot) : null;
        }

        void place(float x, float y, float width, float height) {
            setBounds(MathUtils.round(x), MathUtils.round(y), width, height);
            Offer offer = offer();
            boolean free = slot == FREE;
            caption.setText(UiTheme.upper(getText(free ? "NewCampaign.drop.noContract"
                  : offer != null ? "NewCampaign.drop.operation" : ready() ? "NewCampaign.drop.noOffer"
                  : "NewCampaign.drop.incomingOne")));
            title.setText(free ? UiTheme.upper(getText("NewCampaign.drop.landFree"))
                  : offer == null ? "" : UiTheme.upper(offer.name()));
            objective.setText(free ? getText("NewCampaign.drop.market") : offer == null ? "" : offer.objective());
            target.setText(free ? home == null ? "" : home.name() : offer == null ? "" : offer.target());
            months.setText(free ? getText("NewCampaign.drop.offersLater") : offer == null ? ""
                  : getFormattedText("NewCampaign.drop.months", offer.months()));
            assessment.setText(offer == null ? "" : offer.assessment());
            assessment.setColor(offer == null ? SetupColors.MUTED : severity(offer.difficulty()));
            amount.setText(offer == null ? "" : offer.pay());
            perMonth.setVisible(offer != null);

            float textX = CARD_PAD + CARD_EMBLEM + 12;
            float textWidth = width - textX - CARD_PAD;
            caption.pack();
            caption.setPosition(textX, MathUtils.round(height - CARD_PAD - caption.getHeight()));
            title.pack();
            title.setWidth(Math.min(title.getPrefWidth(), textWidth));
            title.setPosition(textX, MathUtils.round(caption.getY() - 2 - title.getHeight()));
            narrowTitle.setText(title.getText());
            narrowTitle.pack();
            narrowTitle.setWidth(Math.min(narrowTitle.getPrefWidth(), textWidth));
            narrowTitle.setPosition(textX,
                  MathUtils.round(title.getY() + (title.getHeight() - narrowTitle.getHeight()) / 2));
            boolean fits = title.getPrefWidth() <= textWidth;
            title.setVisible(fits);
            narrowTitle.setVisible(!fits);
            objective.pack();
            objective.setWidth(Math.min(objective.getPrefWidth(), textWidth));
            objective.setPosition(textX, MathUtils.round(title.getY() - 2 - objective.getHeight()));
            float divider = divider();
            amount.pack();
            amount.setPosition(MathUtils.round(width - CARD_PAD - amount.getWidth()),
                  MathUtils.round(divider - 10 - amount.getHeight()));
            perMonth.pack();
            perMonth.setPosition(MathUtils.round(width - CARD_PAD - perMonth.getWidth()),
                  MathUtils.round(amount.getY() - perMonth.getHeight()));
            float leftWidth = width - 2 * CARD_PAD - (offer == null ? 0 : amount.getWidth() + 10);
            target.pack();
            target.setWidth(Math.min(target.getPrefWidth(), leftWidth));
            target.setPosition(CARD_PAD, MathUtils.round(divider - 10 - target.getHeight()));
            months.pack();
            months.setWidth(Math.min(months.getPrefWidth(), leftWidth));
            months.setPosition(CARD_PAD, MathUtils.round(target.getY() - 2 - months.getHeight()));
            assessment.pack();
            assessment.setPosition(CARD_PAD, MathUtils.round(months.getY() - 2 - assessment.getHeight()));
        }

        private float divider() {
            return MathUtils.round(objective.getY() - 10);
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            boolean on = click.isOver() && choosable(slot) && !begun;
            if (on != (hovered == slot)) {
                hovered = on ? slot : hovered == slot ? -1 : hovered;
            }
            lit = SetupColors.ease(lit, chosen == slot && ready() ? 1 : 0, delta);
            hover = SetupColors.ease(hover, on ? 1 : 0, delta);
            title.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, Math.max(lit, hover)));
            narrowTitle.setColor(title.getColor());
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            boolean empty = slot != FREE && offer() == null;
            paint.rect(batch, SetupColors.mix(SetupColors.PLATE, CARD_HOVER, Math.max(lit, hover)),
                  parentAlpha * (empty ? 0.6f : 1), x, y, width, height);
            paint.frame(batch, SetupColors.mix(SetupColors.SUBTLE, SetupColors.CONTROL, hover),
                  parentAlpha * (1 - lit), x, y, width, height, 1);
            paint.frame(batch, UiTheme.MINT, parentAlpha * lit, x, y, width, height, 1);
            paint.ticks(batch, UiTheme.MINT, parentAlpha * lit, x - 5, y - 5, width + 10, height + 10, 10, 2);
            float ex = x + CARD_PAD;
            float ey = MathUtils.round(y + height - CARD_PAD - CARD_EMBLEM);
            if (slot == FREE) {
                // Landing free: a ring round an arrow pointing down to the world
                Color ink = SetupColors.mix(SetupColors.MUTED, UiTheme.TEXT, Math.max(lit, hover));
                paint.dot(batch, ink, parentAlpha, ex + CARD_EMBLEM / 2, ey + CARD_EMBLEM / 2, CARD_EMBLEM - 4, false);
                paint.rect(batch, ink, parentAlpha, MathUtils.round(ex + CARD_EMBLEM / 2 - 0.5f), ey + 15, 1.5f, 13);
                paint.arrow(batch, ink, parentAlpha, ex + CARD_EMBLEM / 2 + 0.25f, ey + 14, 10, -90);
            } else if (slot < emblems.length && emblems[slot] != null && !empty) {
                paint.image(batch, emblems[slot], tints[slot], parentAlpha, ex, ey, CARD_EMBLEM, CARD_EMBLEM);
            } else if (empty && !ready()) {
                // Waiting for the offers: a bar running along under the caption
                float run = Interpolation.sine.apply(((time + slot * 0.2f) % RUN) / RUN);
                float track = width - 2 * CARD_PAD;
                float start = Math.max(0, -RUNNER + (track + RUNNER) * run);
                float end = Math.min(track, -RUNNER + (track + RUNNER) * run + RUNNER);
                float barY = MathUtils.round(y + caption.getY() - 10);
                paint.rect(batch, SetupColors.SUBTLE, parentAlpha, x + CARD_PAD, barY, track, 1);
                if (end > start) {
                    paint.rect(batch, UiTheme.MINT, parentAlpha * 0.8f, x + CARD_PAD + start, barY, end - start, 1);
                }
            }
            if (!empty) {
                paint.rect(batch, SetupColors.SUBTLE, parentAlpha, x + CARD_PAD, y + divider(), width - 2 * CARD_PAD,
                      1);
            }
            super.draw(batch, parentAlpha);
        }
    }

    /**
     * A system the page marks on the map: the starting world, or an offer's target, clicked to choose the offer;
     * named beside the mark, with a word under its name.
     */
    private final class Pin extends Actor {
        private static final float SIZE = 28;
        /** The sides of the mark its words may stand on. */
        private static final int SIDES = 4;
        private final String id;
        private final int slot;
        private final Label name;
        private final Label line;
        private final ClickListener click;
        private boolean shown;
        private float hover;

        Pin(String id, String systemName, String word, int slot) {
            this.id = id;
            this.slot = slot;
            setSize(SIZE, SIZE);
            name = label(UiTheme.upper(systemName), "hud-caption", 12, UiTheme.TEXT);
            line = label(word, "hud-body", 12, SetupColors.MUTED);
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    pick();
                }
            };
            if (slot >= 0) {
                addListener(click);
            } else {
                setTouchable(Touchable.disabled);
            }
        }

        /** Chooses the next offer to this target after the one chosen, or the first. */
        private void pick() {
            List<Offer> offers = offers();
            for (int i = 1; i <= offers.size(); i++) {
                int at = (chosen + i) % offers.size();
                if (offers.get(at).targetId().equals(id)) {
                    choose(at);
                    return;
                }
            }
        }

        private boolean lit() {
            Offer offer = chosen();
            return slot >= 0 && offer != null && offer.targetId().equals(id);
        }

        /** Moves the mark to where the map shows its system; {@link #arrange} then sets its words beside it. */
        void follow() {
            shown = listener.locate(id, from);
            setVisible(shown);
            name.setVisible(shown && ready() || shown && slot < 0);
            line.setVisible(name.isVisible());
            if (!shown) {
                return;
            }
            setPosition(MathUtils.round(from.x - SIZE / 2), MathUtils.round(from.y - SIZE / 2));
            boolean lit = lit() || slot < 0;
            name.setColor(lit ? UiTheme.TEXT : SetupColors.SECOND);
            line.setColor(lit ? SetupColors.SECOND : SetupColors.MUTED);
        }

        /**
         * Sets the mark's words on the side of it where they cover the least: of the room's edge, the words and marks
         * in {@code taken}, and the course legs in {@code legs}; then adds them to {@code taken}.
         */
        void arrange(FloatArray taken, FloatArray legs) {
            if (!name.isVisible()) {
                return;
            }
            name.pack();
            line.pack();
            float x = getX() + SIZE / 2;
            float y = getY() + SIZE / 2;
            float words = Math.max(name.getWidth(), line.getWidth());
            float tall = name.getHeight() + line.getHeight() + 2;
            int best = 0;
            float least = Float.MAX_VALUE;
            for (int side = 0; side < SIDES; side++) {
                side(side, x, y, words, tall);
                // Ties go to the right, then the left, then above and below
                float cost = side + covers(taken, legs);
                if (cost < least) {
                    least = cost;
                    best = side;
                }
            }
            side(best, x, y, words, tall);
            float top = spot.y + spot.height;
            name.setPosition(MathUtils.round(align(best, name, x)), MathUtils.round(top - name.getHeight()));
            line.setPosition(MathUtils.round(align(best, line, x)), MathUtils.round(spot.y));
            taken.addAll(spot.x, spot.y, spot.x + spot.width, top);
        }

        /** Sets {@link #spot} to the words' box on {@code side} of the mark at {@code x}, {@code y}. */
        private void side(int side, float x, float y, float words, float tall) {
            switch (side) {
                case 0 -> spot.set(x + 16, y - 1 - line.getHeight(), words, tall);
                case 1 -> spot.set(x - 16 - words, y - 1 - line.getHeight(), words, tall);
                case 2 -> spot.set(x - words / 2, y + 14, words, tall);
                default -> spot.set(x - words / 2, y - 14 - tall, words, tall);
            }
        }

        private float align(int side, Label label, float x) {
            return switch (side) {
                case 0 -> spot.x;
                case 1 -> spot.x + spot.width - label.getWidth();
                default -> x - label.getWidth() / 2;
            };
        }

        /** What the words at {@link #spot} cover: much for leaving the room or crossing a leg, more as they overlap. */
        private float covers(FloatArray taken, FloatArray legs) {
            float cost = room.contains(spot) ? 0 : 10_000;
            for (int i = 0; i < taken.size; i += 4) {
                float across = Math.min(spot.x + spot.width, taken.get(i + 2)) - Math.max(spot.x, taken.get(i));
                float up = Math.min(spot.y + spot.height, taken.get(i + 3)) - Math.max(spot.y, taken.get(i + 1));
                if (across > 0 && up > 0) {
                    cost += across * up;
                }
            }
            for (int i = 0; i < legs.size; i += 4) {
                if (Intersector.intersectSegmentRectangle(legs.get(i), legs.get(i + 1), legs.get(i + 2),
                      legs.get(i + 3), spot)) {
                    cost += 400;
                }
            }
            return cost;
        }

        @Override
        public boolean remove() {
            name.remove();
            line.remove();
            return super.remove();
        }

        void keepOut(FloatArray boxes) {
            if (!shown) {
                return;
            }
            float pad = 6;
            float left = Math.min(getX(), Math.min(name.getX(), line.getX())) - pad;
            float right = Math.max(getRight(), Math.max(name.getRight(), line.getRight())) + pad;
            boxes.addAll(left, line.getY() - pad, right, Math.max(getTop(), name.getTop()) + pad);
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX() + SIZE / 2;
            float y = getY() + SIZE / 2;
            if (slot < 0) {
                paint.hoop(batch, UiTheme.MINT, parentAlpha * 0.8f, x - 13, y - 13, 26, 26);
                paint.dot(batch, UiTheme.MINT, parentAlpha, x, y, 9, true);
                return;
            }
            boolean lit = lit();
            Color color = lit ? UiTheme.MINT : SetupColors.mix(COURSE, UiTheme.TEXT, hover);
            paint.dot(batch, color, parentAlpha, x, y, 13, false);
            paint.dot(batch, color, parentAlpha, x, y, 4, true);
            if (lit) {
                paint.hoop(batch, UiTheme.MINT, parentAlpha * 0.7f, x - 16, y - 16, 32, 32);
            }
        }
    }

    /** Whether the force sets off for the target as it lands: its words at the left, a switch at the right. */
    private final class Switch extends Group {
        private final Label name;
        private final ClickListener click;
        private float on = 1;
        private float hover;

        Switch() {
            setTransform(false);
            name = ui.label(getText("NewCampaign.drop.setCourse"), "hud-body", 13, SetupColors.SECOND);
            name.setTouchable(Touchable.disabled);
            addActor(name);
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (!begun) {
                        setCourse = !setCourse;
                    }
                }
            };
            addListener(click);
            ui.tip(this).getActor().setText(getText("NewCampaign.drop.setCourse.tip"));
        }

        @Override
        protected void sizeChanged() {
            name.pack();
            name.setPosition(0, MathUtils.round((getHeight() - name.getHeight()) / 2));
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            on = SetupColors.ease(on, setCourse ? 1 : 0, delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            name.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, hover));
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float width = 36;
            float height = 18;
            float knob = 10;
            float x = getX() + getWidth() - width;
            float y = MathUtils.round(getY() + (getHeight() - height) / 2);
            paint.rect(batch, ROLL_FILL, parentAlpha * on, x, y, width, height);
            paint.frame(batch, SetupColors.mix(SetupColors.CONTROL, UiTheme.MINT, on), parentAlpha, x, y, width,
                  height, 1);
            paint.rect(batch, SetupColors.mix(SetupColors.MUTED, UiTheme.MINT, on), parentAlpha,
                  MathUtils.round(x + 4 + (width - 8 - knob) * on), y + (height - knob) / 2, knob, knob);
            super.draw(batch, parentAlpha);
        }
    }

    /**
     * The drop button: held down, by the pointer or the space bar, until it fills, the force drops. Grey until the
     * offers have come.
     */
    private final class DropButton extends Group {
        private final Label title;
        private final Label note;
        private final ClickListener over;
        private float on;
        private float hover;

        DropButton() {
            setTransform(false);
            title = ui.label(UiTheme.upper(getText("NewCampaign.drop.begin")), "hud-heading", 24, INK);
            title.setTouchable(Touchable.disabled);
            addActor(title);
            note = ui.label("", "hud-body", 12, INK);
            note.setTouchable(Touchable.disabled);
            addActor(note);
            over = new ClickListener();
            addListener(over);
            addListener(new InputListener() {
                @Override
                public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                    holdingPointer = true;
                    return true;
                }

                @Override
                public void touchUp(InputEvent event, float x, float y, int pointer, int button) {
                    holdingPointer = false;
                }
            });
        }

        boolean enabled() {
            return ready() && !begun;
        }

        @Override
        protected void sizeChanged() {
            place();
        }

        private void place() {
            float textX = 70;
            title.pack();
            note.pack();
            float block = title.getHeight() + note.getHeight() - 4;
            float bottom = MathUtils.round((getHeight() - block) / 2);
            note.setPosition(textX, bottom);
            title.setPosition(textX, MathUtils.round(bottom + note.getHeight() - 4));
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            String said = getText(begun ? "NewCampaign.drop.dropping" : ready() ? "NewCampaign.drop.hold"
                  : "NewCampaign.drop.wait");
            if (!said.contentEquals(note.getText())) {
                note.setText(said);
                place();
            }
            on = SetupColors.ease(on, enabled() || begun ? 1 : 0, delta);
            hover = SetupColors.ease(hover, over.isOver() && enabled() ? 1 : 0, delta);
            Color ink = SetupColors.mix(SetupColors.DIM, INK, on);
            title.setColor(ink);
            note.setColor(ink.r, ink.g, ink.b, 0.75f);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            paint.rect(batch, SetupColors.PLATE, parentAlpha, x, y, width, height);
            paint.ticks(batch, SetupColors.CONTROL, parentAlpha * (1 - on), x, y, width, height, 8, 2);
            paint.rect(batch, SetupColors.INVERSE, parentAlpha * on, x, y, width, height);
            paint.rect(batch, INK, parentAlpha * on * hover * 0.08f, x, y, width, height);
            // Held, the plate darkens from the left as it fills; begun, it stays full while the force drops
            float filled = begun ? 1 : held;
            if (filled > 0) {
                paint.rect(batch, INK, parentAlpha * on * 0.14f, x, y, MathUtils.round(width * filled), height);
                paint.rect(batch, INK, parentAlpha * on, x, y, MathUtils.round(width * filled), 3);
            }
            Color ink = SetupColors.mix(SetupColors.DIM, INK, on);
            float cx = x + 36;
            float cy = y + height / 2;
            paint.dot(batch, ink, parentAlpha, cx, cy, 34, false);
            paint.rect(batch, ink, parentAlpha, MathUtils.round(cx - 0.75f), cy - 3, 1.5f, 11);
            paint.arrow(batch, ink, parentAlpha, cx, cy - 5, 11, -90);
            super.draw(batch, parentAlpha);
        }
    }
}
