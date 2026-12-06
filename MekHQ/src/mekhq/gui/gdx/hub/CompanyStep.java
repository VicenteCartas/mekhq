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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.FloatArray;
import jakarta.annotation.Nullable;
import megamek.client.ui.clientGUI.boardview.gpu.GpuMeeplePreview;
import megamek.client.ui.gdx.UiButton;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiTheme;
import megamek.common.icons.Camouflage;
import megamek.common.units.Entity;
import megamek.logging.MMLogger;
import mekhq.campaign.icons.StandardFormationIcon;
import mekhq.campaign.universe.Faction;
import mekhq.gui.gdx.hub.CompanyChoices.Emblem;
import mekhq.gui.gdx.hub.CompanyChoices.Swatch;

/**
 * The new-campaign flow's fourth step: the company itself. Down the left its charter, which takes its name and sums up
 * what was chosen so far; on the right the colours it paints its units in and the icon it flies; and between them a
 * 'Mek on a board hex in those colours, drawn as the board draws it, which can be turned.
 */
final class CompanyStep extends Group {
    private static final MMLogger LOGGER = MMLogger.create(CompanyStep.class);

    /** What the page asks of the flow. */
    interface Listener {
        /** The company's name is now {@code name}. */
        void named(String name);

        /** The player went on with the company as it is. */
        void proceed();
    }

    private static final float MARGIN = 40;
    /** The charter's width, where its top sits below the stage's, and how far its contents are inset. */
    private static final float CHARTER_WIDTH = 428;
    private static final float CHARTER_TOP = 215;
    private static final float CHARTER_PAD = 24;
    /** The name field's height, and how much larger than the heading font its text is drawn. */
    private static final float FIELD_HEIGHT = 56;
    private static final float FIELD_SCALE = 1.5f;
    private static final float WORLD_RING = 30;
    private static final int NAME_LENGTH = 32;
    /** From one fact to the next, and where their values start. */
    private static final float FACT_STEP = 30;
    private static final float VALUE_X = 128;
    /** The colours' and the icon's pictures on the charter. */
    private static final float SAMPLE = 52;
    /** The locker's width, the room between the button's top and its bottom, and how far its contents are inset. */
    private static final float LOCKER_WIDTH = 360;
    private static final float LOCKER_GAP = 24;
    private static final float LOCKER_PAD = 16;
    private static final int COLUMNS = 5;
    private static final float CELL = 58;
    private static final float CELL_GAP = 7;
    private static final float EMBLEM = 56;
    private static final int EMBLEMS = 4;
    private static final float TAB_HEIGHT = 28;
    private static final float TAB_SPACE = 22;
    /** How many pixels across the pictures are read at. */
    private static final int THUMB = 128;
    /** How many pictures are read together. */
    private static final int BATCH = 10;
    /** How far the 'Mek starts turned, how far a drag turns it per stage unit, and how fast a spin dies away. */
    private static final float START_TURN = -25;
    private static final float DRAG_TURN = 0.45f;
    private static final float SPIN_DECAY = 3.5f;
    /** The colours a company starts in. */
    private static final String FIRST_COLOURS = "Splinter Blue";
    private static final float ROLL_TIME = 0.32f;

    private enum Tab {
        PATTERNS("patterns"),
        SOLIDS("solids"),
        FAMOUS("famous");

        private final String key;

        Tab(String key) {
            this.key = key;
        }

        String title() {
            return getText("NewCampaign.company.tab." + key);
        }
    }

    /** The colours and year the 'Mek is wanted painted in. */
    private record Request(boolean clan, int year, Camouflage camouflage) {
    }

    /** A token read, or none when the 'Mek could not be drawn. */
    private record Ready(@Nullable GpuMeeplePreview.Token token) {
    }

    private final UiKit ui;
    private final SetupPaint paint;
    private final SetupImages images;
    private final GpuMeeplePreview preview;
    private final Listener listener;
    private final Label heading;
    private final Label subtitle;
    private final Label note;
    private final UiButton proceed;
    private final Charter charter;
    private final Locker locker;
    private final Viewer viewer;
    /** The world chosen, ringed on the map beside the 'Mek, and where it shows; NaN while it does not. */
    private final Label worldName;
    private float worldX = Float.NaN;
    private float worldY = Float.NaN;
    /** Each picture read so far, by its key, and the keys asked for, read or not. */
    private final Map<String, Texture> pictures = new HashMap<>();
    private final Set<String> asked = new HashSet<>();
    private final Map<Tab, List<Swatch>> swatches = new HashMap<>();
    private List<Emblem> emblems = List.of();
    private Tab tab = Tab.PATTERNS;
    private @Nullable Swatch colours;
    private @Nullable Emblem emblem;
    private @Nullable Faction faction;
    private int year;
    private boolean busy;
    private boolean failed;
    /** The worker that paints the 'Mek, the latest painting asked of it, and the last it finished. */
    private final ExecutorService painter = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "Company preview");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicReference<Request> wanted = new AtomicReference<>();
    private final AtomicReference<Ready> painted = new AtomicReference<>();
    /** The painter's own: the 'Mek it paints, and for what. */
    private @Nullable Entity model;
    private @Nullable String modelFor;
    private boolean tokenShown;
    private @Nullable TextureRegion drawn;

    CompanyStep(UiKit ui, SetupPaint paint, SetupImages images, GpuMeeplePreview preview, Listener listener) {
        this.ui = ui;
        this.paint = paint;
        this.images = images;
        this.preview = preview;
        this.listener = listener;
        setTransform(false);
        heading = ui.label(UiTheme.upper(getText("NewCampaign.company.heading")), "hud-heading", 40, UiTheme.TEXT);
        subtitle = ui.label("", "hud-body", 16, SetupColors.SECOND);
        note = ui.label("", "hud-body", 13, SetupColors.MUTED);
        note.setAlignment(Align.center);
        for (Label label : new Label[] { heading, subtitle, note }) {
            label.setTouchable(Touchable.disabled);
            addActor(label);
        }
        worldName = ui.label("", "hud-name", 13, UiTheme.TEXT);
        worldName.setTouchable(Touchable.disabled);
        viewer = new Viewer();
        addActor(viewer);
        charter = new Charter();
        addActor(charter);
        locker = new Locker();
        addActor(locker);
        proceed = ui.button("button-primary", null, ui.cased("button", getText("NewCampaign.company.proceed")),
              null);
        UiKit.size(proceed.getLabel(), UiTheme.CAPS_FONT, 16);
        UiKit.onChange(proceed, this::go);
        addActor(proceed);
    }

    /**
     * Offers the company a name, colours and an icon for a force serving {@code serving}, called {@code allegiance},
     * starting in {@code year} of the era {@code eraName} on {@code world}. What was chosen before stays chosen where
     * it can.
     */
    void offer(Faction serving, String allegiance, int startYear, String eraName, String world) {
        boolean changed = faction != serving || year != startYear;
        faction = serving;
        year = startYear;
        charter.show(serving, allegiance, startYear, eraName, world);
        worldName.setText(UiTheme.upper(world));
        worldName.pack();
        if (changed) {
            swatches.put(Tab.PATTERNS, CompanyChoices.patterns());
            swatches.put(Tab.SOLIDS, CompanyChoices.solids());
            swatches.put(Tab.FAMOUS, CompanyChoices.famous(serving, startYear));
            List<Emblem> offered = CompanyChoices.emblems(serving, startYear);
            emblems = offered.subList(0, Math.min(EMBLEMS, offered.size()));
            if (emblem == null || !emblems.contains(emblem)) {
                emblem = emblems.isEmpty() ? null : emblems.get(0);
            }
            readEmblems();
            locker.offer();
        }
        if (colours == null) {
            colours = first();
        }
        if (charter.name().isBlank()) {
            roll();
        }
        Tab holding = holding(colours);
        show(holding == null ? tab : holding);
        paint();
        refresh();
    }

    private @Nullable Swatch first() {
        List<Swatch> patterns = swatches.getOrDefault(Tab.PATTERNS, List.of());
        for (Swatch swatch : patterns) {
            if (swatch.name().equals(FIRST_COLOURS)) {
                return swatch;
            }
        }
        if (!patterns.isEmpty()) {
            return patterns.get(0);
        }
        List<Swatch> solids = swatches.getOrDefault(Tab.SOLIDS, List.of());
        return solids.isEmpty() ? null : solids.get(0);
    }

    /** The tab holding {@code swatch}, or null when none does. */
    private @Nullable Tab holding(@Nullable Swatch swatch) {
        if (swatch == null) {
            return null;
        }
        for (Tab each : Tab.values()) {
            if (swatches.getOrDefault(each, List.of()).contains(swatch)) {
                return each;
            }
        }
        return null;
    }

    /** Rolls a name for the company. */
    void roll() {
        if (faction == null) {
            return;
        }
        String name = CompanyChoices.randomName(faction);
        if (name.length() > NAME_LENGTH) {
            name = name.substring(0, NAME_LENGTH).trim();
        }
        charter.name(name);
        charter.die.roll();
    }

    /** The company's name as typed. */
    String name() {
        return charter.name().trim();
    }

    /** The colours chosen, or null when there are none to choose from. */
    @Nullable Camouflage camouflage() {
        return colours == null ? null : colours.camouflage();
    }

    /** The icon chosen, or null when there are none to choose from. */
    @Nullable StandardFormationIcon icon() {
        return emblem == null ? null : emblem.icon();
    }

    /** Chooses the colours {@code by} along, a row along for {@link #COLUMNS}. */
    void move(int by) {
        List<Swatch> shown = swatches.getOrDefault(tab, List.of());
        if (shown.isEmpty()) {
            return;
        }
        int at = colours == null ? -1 : shown.indexOf(colours);
        choose(shown.get(at < 0 ? 0 : MathUtils.clamp(at + by, 0, shown.size() - 1)));
    }

    /** Shows the next tab with colours in it, or the one before when {@code by} is negative. */
    void cycleTab(int by) {
        Tab[] tabs = Tab.values();
        int at = tab.ordinal();
        for (int i = 1; i < tabs.length; i++) {
            Tab next = tabs[Math.floorMod(at + i * Integer.signum(by), tabs.length)];
            if (!swatches.getOrDefault(next, List.of()).isEmpty()) {
                show(next);
                return;
            }
        }
    }

    /** Whether the name field has the keyboard. */
    boolean typing() {
        Stage stage = getStage();
        return stage != null && stage.getKeyboardFocus() == charter.field;
    }

    private void choose(Swatch swatch) {
        colours = swatch;
        locker.reveal();
        paint();
        refresh();
    }

    private void choose(Emblem chosen) {
        emblem = chosen;
        refresh();
    }

    private void show(Tab shown) {
        tab = shown;
        locker.reveal();
        place();
    }

    private void go() {
        if (!busy && !name().isEmpty()) {
            listener.proceed();
        }
    }

    /** Whether the page is waiting for the campaign to be built: it cannot go on again until it fails. */
    void busy(boolean waiting) {
        busy = waiting;
        failed = false;
        tell();
        refresh();
    }

    /** The campaign could not be built, for {@code reason}; the page can go on again. */
    void failed(String reason) {
        busy(false);
        failed = true;
        note.setColor(SetupColors.DANGER);
        note.setText(getFormattedText("NewCampaign.era.failed", reason));
        place();
    }

    private void tell() {
        if (failed) {
            return;
        }
        note.setColor(SetupColors.MUTED);
        note.setText(busy ? getText("NewCampaign.era.building") : "");
        place();
    }

    private void refresh() {
        proceed.setDisabled(busy || name().isEmpty());
        charter.refresh();
    }

    /** Whether the page's pictures are read and the 'Mek is drawn in the colours chosen. */
    boolean ready() {
        return images.idle() && tokenShown && wanted.get() == null && painted.get() == null && drawn != null;
    }

    // region Pictures

    private static String key(Camouflage camouflage) {
        return "camo:" + camouflage.getCategory() + '/' + camouflage.getFilename();
    }

    private static String key(Emblem shown) {
        return "icon:" + shown.icon();
    }

    private @Nullable Texture picture(@Nullable Swatch swatch) {
        return swatch == null ? null : pictures.get(key(swatch.camouflage()));
    }

    private @Nullable Texture picture(@Nullable Emblem shown) {
        return shown == null ? null : pictures.get(key(shown));
    }

    /** Reads the pictures of {@code wanted} not yet asked for, a few at a time. */
    private void readSwatches(List<Swatch> wantedSwatches) {
        List<Swatch> unread = new ArrayList<>();
        for (Swatch swatch : wantedSwatches) {
            if (asked.add(key(swatch.camouflage()))) {
                unread.add(swatch);
            }
        }
        for (int from = 0; from < unread.size(); from += BATCH) {
            List<Supplier<java.awt.Image>> read = new ArrayList<>();
            List<Consumer<Texture>> loaded = new ArrayList<>();
            for (Swatch swatch : unread.subList(from, Math.min(unread.size(), from + BATCH))) {
                Camouflage camouflage = swatch.camouflage();
                read.add(camouflage::getBaseImage);
                String key = key(camouflage);
                loaded.add(texture -> pictures.put(key, texture));
            }
            images.load(SetupImages.drawn(read, THUMB, THUMB, true), true, loaded);
        }
    }

    private void readEmblems() {
        List<Supplier<java.awt.Image>> read = new ArrayList<>();
        List<Consumer<Texture>> loaded = new ArrayList<>();
        for (Emblem each : emblems) {
            String key = key(each);
            if (asked.add(key)) {
                read.add(each.icon()::getBaseImage);
                loaded.add(texture -> pictures.put(key, texture));
            }
        }
        if (!read.isEmpty()) {
            images.load(SetupImages.drawn(read, THUMB, THUMB, false), true, loaded);
        }
    }

    // endregion Pictures

    // region Preview

    /** Asks the painter for the 'Mek in the colours chosen; only the latest asked is painted. */
    private void paint() {
        if (colours == null || faction == null) {
            return;
        }
        wanted.set(new Request(faction.isClan(), year, colours.camouflage()));
        painter.execute(this::painting);
    }

    /** On the painter: paints the 'Mek as last asked, unless it has been already. */
    private void painting() {
        Request request = wanted.getAndSet(null);
        if (request == null) {
            return;
        }
        try {
            String wantedFor = request.clan() + "/" + request.year();
            if (!wantedFor.equals(modelFor)) {
                model = CompanyChoices.preview(request.clan(), request.year());
                modelFor = wantedFor;
            }
            if (model == null) {
                painted.set(new Ready(null));
                return;
            }
            model.setCamouflage(request.camouflage());
            painted.set(new Ready(GpuMeeplePreview.prepare(model)));
        } catch (RuntimeException ex) {
            LOGGER.error("Could not paint the company's 'Mek", ex);
            painted.set(new Ready(null));
        }
    }

    /**
     * Draws the 'Mek in the colours chosen, at {@code scale} pixels to the stage unit; on the GPU thread before the
     * stage is drawn, while it does not draw to the screen.
     */
    void renderPreview(float scale) {
        Ready ready = painted.getAndSet(null);
        if (ready != null) {
            preview.show(ready.token());
            tokenShown = true;
        }
        if (!isVisible() || viewer.getWidth() <= 0 || viewer.getHeight() <= 0) {
            return;
        }
        drawn = preview.render(MathUtils.round(viewer.getWidth() * scale), MathUtils.round(viewer.getHeight() * scale),
              viewer.turn);
    }

    // endregion Preview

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
        SetupLayout.action(proceed, note, width);
        // The button keeps its right edge and bottom, and grows to be as wide as the locker over it
        float lockerWidth = Math.max(LOCKER_WIDTH, proceed.getWidth());
        proceed.setWidth(lockerWidth);
        proceed.setX(width - MARGIN - lockerWidth);
        note.setWidth(lockerWidth);
        note.setX(proceed.getX());
        float lockerBottom = proceed.getTop() + LOCKER_GAP;
        locker.place(width - MARGIN - lockerWidth, lockerBottom, lockerWidth,
              Math.max(0, heading.getTop() - lockerBottom));
        float charterTop = MathUtils.round(height - CHARTER_TOP);
        charter.place(MARGIN, charterTop, CHARTER_WIDTH);
        float left = MARGIN + CHARTER_WIDTH + 20;
        float right = locker.getX() - 20;
        viewer.setBounds(MathUtils.round(left), MARGIN, Math.max(0, MathUtils.round(right - left)),
              Math.max(0, charterTop - MARGIN));
    }

    /**
     * Fills {@code boxes} with where the page's text and panels sit, x, y, right and top in stage units, for the map's
     * names to keep out of.
     */
    void keepOut(FloatArray boxes) {
        boxes.clear();
        float pad = 10;
        SetupLayout.keepOut(boxes, heading, subtitle, proceed, note);
        boxes.addAll(charter.getX() - pad, charter.getY() - pad, charter.getRight() + pad, charter.getTop() + pad);
        boxes.addAll(locker.getX() - pad, locker.getY() - pad, locker.getRight() + pad, locker.getTop() + pad);
        boxes.addAll(viewer.getX(), viewer.getY(), viewer.getRight(), viewer.getTop());
    }

    /** Rings the world chosen where its star shows on the stage, at ({@code x}, {@code y}); NaN hides it. */
    void mark(float x, float y) {
        worldX = x;
        worldY = y;
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        float alpha = parentAlpha * getColor().a;
        SetupLayout.shade(paint, batch, alpha, heading, proceed);
        if (!Float.isNaN(worldX) && worldX > charter.getRight() && worldX + WORLD_RING < locker.getX()) {
            paint.spot(batch, SetupColors.BASE, alpha * 0.5f, worldX - WORLD_RING, worldY - WORLD_RING,
                  WORLD_RING * 2, WORLD_RING * 2);
            paint.hoop(batch, UiTheme.MINT, alpha, worldX - WORLD_RING / 2, worldY - WORLD_RING / 2, WORLD_RING,
                  WORLD_RING);
            paint.dot(batch, UiTheme.MINT, alpha, worldX, worldY, 6, true);
            worldName.setPosition(MathUtils.round(worldX + WORLD_RING / 2 + 10),
                  MathUtils.round(worldY - worldName.getHeight() / 2));
            worldName.draw(batch, alpha);
        }
        super.draw(batch, parentAlpha);
    }

    /** Stops the painter; the page is not shown again. */
    void dispose() {
        painter.shutdownNow();
    }

    /** The company's charter: its name, what was chosen so far, its colours and icon, and what is still to come. */
    private final class Charter extends Group {
        private final Label title;
        private final Label place;
        private final Label nameCaption;
        private final TextField field;
        private final Group fieldBox;
        private final GlyphLayout measure = new GlyphLayout();
        private final Die die;
        private final Label[] factCaptions = new Label[3];
        private final Label[] facts = new Label[3];
        private final Label coloursCaption;
        private final Label coloursName;
        private final Label coloursKind;
        private final Label iconCaption;
        private final Label iconName;
        private final Label iconKind;
        private final Label[] laterCaptions = new Label[3];
        private final Label[] later = new Label[3];
        /** Where the dividers run, below the charter's top. */
        private final float[] dividers = new float[4];
        private float fieldY;
        private float fieldWidth;
        private float samplesY;
        private float focus;

        Charter() {
            setTransform(false);
            setTouchable(Touchable.childrenOnly);
            title = ui.label("", "hud-caption", 11, SetupColors.SECOND);
            place = ui.label("", "hud-caption", 11, SetupColors.MUTED);
            nameCaption = caption(getText("NewCampaign.company.name"));
            String[] steps = { "era", "allegiance", "homeWorld" };
            for (int i = 0; i < 3; i++) {
                factCaptions[i] = caption(getText("NewCampaign.step." + steps[i]));
                facts[i] = ui.label("", "hud-body", 15, UiTheme.TEXT);
                facts[i].setEllipsis(true);
            }
            coloursCaption = caption(getText("NewCampaign.company.colours"));
            coloursName = ui.label("", "hud-name", 14, UiTheme.TEXT);
            coloursKind = ui.label("", "hud-body", 12, SetupColors.MUTED);
            iconCaption = caption(getText("NewCampaign.company.icon"));
            iconName = ui.label("", "hud-name", 14, UiTheme.TEXT);
            iconKind = ui.label("", "hud-body", 12, SetupColors.MUTED);
            String[] toCome = { "rules", "force", "support" };
            for (int i = 0; i < 3; i++) {
                laterCaptions[i] = caption(getText("NewCampaign.step." + toCome[i]));
                laterCaptions[i].setColor(SetupColors.DIM);
                later[i] = ui.label(getText("NewCampaign.company.later"), "hud-body", 15, SetupColors.DIM);
            }
            List<Label> all = new ArrayList<>(List.of(title, place, nameCaption, coloursCaption, coloursName,
                  coloursKind, iconCaption, iconName, iconKind));
            all.addAll(List.of(factCaptions));
            all.addAll(List.of(facts));
            all.addAll(List.of(laterCaptions));
            all.addAll(List.of(later));
            for (Label label : all) {
                label.setTouchable(Touchable.disabled);
                addActor(label);
            }
            for (Label label : new Label[] { coloursName, coloursKind, iconName, iconKind }) {
                label.setEllipsis(true);
            }

            TextField.TextFieldStyle style = new TextField.TextFieldStyle(ui.skin.get("hud",
                  TextField.TextFieldStyle.class));
            style.font = ui.skin.getFont("hud-heading");
            style.messageFont = style.font;
            style.messageFontColor = SetupColors.MUTED;
            style.fontColor = UiTheme.TEXT;
            style.background = null;
            style.focusedBackground = null;
            style.cursor = ui.skin.newDrawable("white", UiTheme.MINT);
            field = new TextField("", style);
            field.setMaxLength(NAME_LENGTH);
            field.setMessageText(getText("NewCampaign.company.namePrompt"));
            field.setTextFieldFilter((typed, character) -> character >= ' ');
            UiKit.onChange(field, () -> {
                listener.named(name());
                fit();
                refresh();
            });
            // Esc and Enter leave the field, rather than leaving the page or going on
            field.addCaptureListener(new InputListener() {
                @Override
                public boolean keyDown(InputEvent event, int keycode) {
                    if (keycode != Input.Keys.ESCAPE && keycode != Input.Keys.ENTER
                          && keycode != Input.Keys.NUMPAD_ENTER) {
                        return false;
                    }
                    Stage stage = getStage();
                    if (stage != null) {
                        stage.setKeyboardFocus(null);
                    }
                    event.stop();
                    return true;
                }
            });
            fieldBox = new Group();
            fieldBox.setTransform(true);
            fieldBox.setScale(FIELD_SCALE);
            fieldBox.addActor(field);
            addActor(fieldBox);
            die = new Die();
            addActor(die);
        }

        private Label caption(String text) {
            return ui.label(UiTheme.upper(text), "hud-caption", 10.5f, SetupColors.MUTED);
        }

        String name() {
            return field.getText();
        }

        void name(String name) {
            field.setText(name);
            field.setCursorPosition(name.length());
            listener.named(CompanyStep.this.name());
            fit();
            refresh();
        }

        void show(Faction serving, String allegiance, int startYear, String eraName, String world) {
            String kind = serving.isMercenary() ? "charter" : serving.isPirate() ? "band" : "commission";
            title.setText(UiTheme.upper(getText("NewCampaign.company." + kind)));
            place.setText(UiTheme.upper(getFormattedText("NewCampaign.company.place", world,
                  String.valueOf(startYear))));
            facts[0].setText(getFormattedText("NewCampaign.company.era", String.valueOf(startYear), eraName));
            facts[1].setText(allegiance);
            facts[2].setText(world);
        }

        /** Shows the colours and icon chosen. */
        void refresh() {
            coloursName.setText(colours == null ? "" : colours.name());
            coloursKind.setText(colours == null ? "" : colours.kind());
            iconName.setText(emblem == null ? "" : emblem.name());
            iconKind.setText(emblem == null ? "" : emblem.kind());
        }

        /** Lays the charter out from its top left at ({@code x}, {@code top}), {@code width} wide. */
        void place(float x, float top, float width) {
            float inner = width - 2 * CHARTER_PAD;
            // Distances from the charter's top
            title.pack();
            place.pack();
            float at = CHARTER_PAD;
            float titleAt = at;
            at += title.getHeight() + 14;
            dividers[0] = at;
            at += 18;
            nameCaption.pack();
            float nameCaptionAt = at;
            at += nameCaption.getHeight() + 10;
            float fieldAt = at;
            at += FIELD_HEIGHT + 22;
            dividers[1] = at;
            at += 20;
            float factsAt = at;
            at += 2 * FACT_STEP + 16 + 20;
            dividers[2] = at;
            at += 20;
            coloursCaption.pack();
            float samplesCaptionAt = at;
            at += coloursCaption.getHeight() + 10;
            float samplesAt = at;
            at += SAMPLE + 22;
            dividers[3] = at;
            at += 20;
            float laterAt = at;
            at += 2 * FACT_STEP + 16 + CHARTER_PAD;
            float height = at;
            setBounds(MathUtils.round(x), MathUtils.round(top - height), width, height);

            title.setPosition(CHARTER_PAD, MathUtils.round(height - titleAt - title.getHeight()));
            place.setPosition(MathUtils.round(width - CHARTER_PAD - place.getWidth()), title.getY());
            nameCaption.setPosition(CHARTER_PAD, MathUtils.round(height - nameCaptionAt - nameCaption.getHeight()));
            fieldY = MathUtils.round(height - fieldAt - FIELD_HEIGHT);
            fieldWidth = inner - FIELD_HEIGHT - 12;
            fit();
            die.setBounds(CHARTER_PAD + fieldWidth + 12, fieldY, FIELD_HEIGHT, FIELD_HEIGHT);
            for (int i = 0; i < 3; i++) {
                rows(factCaptions[i], facts[i], height - factsAt - i * FACT_STEP, inner);
                rows(laterCaptions[i], later[i], height - laterAt - i * FACT_STEP, inner);
            }
            iconCaption.pack();
            float column = (inner - 16) / 2;
            coloursCaption.setPosition(CHARTER_PAD, MathUtils.round(height - samplesCaptionAt
                  - coloursCaption.getHeight()));
            iconCaption.setPosition(CHARTER_PAD + column + 16, coloursCaption.getY());
            samplesY = MathUtils.round(height - samplesAt - SAMPLE);
            sample(coloursName, coloursKind, CHARTER_PAD, column);
            sample(iconName, iconKind, CHARTER_PAD + column + 16, column);
        }

        /** Sizes the name down from its full size as far as it must to show whole in the field. */
        private void fit() {
            if (fieldWidth <= 0) {
                return;
            }
            float room = fieldWidth - 2 * 16;
            measure.setText(field.getStyle().font, field.getText());
            float scale = MathUtils.clamp(room / (measure.width + 8), 1, FIELD_SCALE);
            float textHeight = field.getPrefHeight();
            field.setSize(room / scale, textHeight);
            fieldBox.setScale(scale);
            fieldBox.setSize(field.getWidth(), textHeight);
            fieldBox.setPosition(CHARTER_PAD + 16, MathUtils.round(fieldY + (FIELD_HEIGHT - textHeight * scale) / 2));
        }

        /** Puts a fact's {@code caption} and {@code value} on the row whose top is {@code rowTop}. */
        private void rows(Label caption, Label value, float rowTop, float inner) {
            caption.pack();
            value.pack();
            value.setWidth(Math.min(value.getPrefWidth(), inner - VALUE_X));
            float middle = rowTop - value.getHeight() / 2;
            value.setPosition(CHARTER_PAD + VALUE_X, MathUtils.round(middle - value.getHeight() / 2));
            caption.setPosition(CHARTER_PAD, MathUtils.round(middle - caption.getHeight() / 2));
        }

        private void sample(Label name, Label kind, float x, float column) {
            float textX = x + SAMPLE + 12;
            float room = column - SAMPLE - 12;
            name.pack();
            kind.pack();
            name.setWidth(Math.min(name.getPrefWidth(), room));
            kind.setWidth(Math.min(kind.getPrefWidth(), room));
            name.setPosition(textX, MathUtils.round(samplesY + SAMPLE / 2 + 1));
            kind.setPosition(textX, MathUtils.round(samplesY + SAMPLE / 2 - 3 - kind.getHeight()));
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            focus = SetupColors.ease(focus, typing() ? 1 : 0, delta);
            // The samples' names may have changed length
            float column = (getWidth() - 2 * CHARTER_PAD - 16) / 2;
            sample(coloursName, coloursKind, CHARTER_PAD, column);
            sample(iconName, iconKind, CHARTER_PAD + column + 16, column);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            paint.rect(batch, SetupColors.PANEL, parentAlpha, x, y, width, height);
            paint.frame(batch, SetupColors.SUBTLE, parentAlpha, x, y, width, height, 1);
            paint.ticks(batch, UiTheme.MINT, parentAlpha * 0.9f, x - 6, y - 6, width + 12, height + 12, 12, 2);
            for (float divider : dividers) {
                paint.rect(batch, SetupColors.SUBTLE, parentAlpha, x + CHARTER_PAD, y + height - divider,
                      width - 2 * CHARTER_PAD, 1);
            }
            float fieldX = x + CHARTER_PAD;
            paint.rect(batch, SetupColors.PLATE, parentAlpha, fieldX, y + fieldY, fieldWidth, FIELD_HEIGHT);
            paint.frame(batch, SetupColors.mix(SetupColors.CONTROL, UiTheme.MINT, focus), parentAlpha, fieldX,
                  y + fieldY, fieldWidth, FIELD_HEIGHT, 1);
            if (focus > 0.01f) {
                paint.rect(batch, UiTheme.MINT, parentAlpha * focus, fieldX, y + fieldY, fieldWidth, 2);
            }
            float column = (width - 2 * CHARTER_PAD - 16) / 2;
            swatch(batch, parentAlpha, picture(colours), x + CHARTER_PAD, true);
            swatch(batch, parentAlpha, picture(emblem), x + CHARTER_PAD + column + 16, false);
            super.draw(batch, parentAlpha);
        }

        private void swatch(Batch batch, float alpha, @Nullable Texture texture, float x, boolean framed) {
            float sampleY = getY() + samplesY;
            if (texture != null) {
                paint.image(batch, texture, Color.WHITE, alpha, x, sampleY, SAMPLE, SAMPLE);
            } else {
                paint.rect(batch, SetupColors.PLATE, alpha, x, sampleY, SAMPLE, SAMPLE);
            }
            if (framed) {
                paint.frame(batch, SetupColors.SUBTLE, alpha, x, sampleY, SAMPLE, SAMPLE, 1);
            }
        }
    }

    /** A die beside the name: a click rolls a name, and its face turns as it does. */
    private final class Die extends Actor {
        private final ClickListener click;
        private float hover;
        private float rolling;
        private int face = 5;

        Die() {
            setTouchable(Touchable.enabled);
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    CompanyStep.this.roll();
                }
            };
            addListener(click);
        }

        void roll() {
            rolling = ROLL_TIME;
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            if (rolling > 0) {
                int before = (int) (rolling / 0.06f);
                rolling = Math.max(0, rolling - delta);
                if ((int) (rolling / 0.06f) != before || rolling == 0) {
                    int next = MathUtils.random(1, 5);
                    face = next >= face ? next + 1 : next;
                }
            }
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float size = getWidth();
            paint.rect(batch, SetupColors.HOVER, parentAlpha * hover, x, y, size, size);
            paint.frame(batch, SetupColors.mix(SetupColors.CONTROL, UiTheme.MINT, hover), parentAlpha, x, y, size,
                  size, 1);
            float body = 26;
            float left = x + (size - body) / 2;
            float bottom = y + (size - body) / 2;
            Color line = SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, hover);
            paint.frame(batch, line, parentAlpha, MathUtils.round(left), MathUtils.round(bottom), body, body, 1.5f);
            float middleX = left + body / 2;
            float middleY = bottom + body / 2;
            float step = 7;
            for (int[] pip : pips(face)) {
                paint.dot(batch, line, parentAlpha, middleX + pip[0] * step, middleY + pip[1] * step, 4.5f, true);
            }
        }

        private static int[][] pips(int face) {
            return switch (face) {
                case 1 -> new int[][] { { 0, 0 } };
                case 2 -> new int[][] { { -1, 1 }, { 1, -1 } };
                case 3 -> new int[][] { { -1, 1 }, { 0, 0 }, { 1, -1 } };
                case 4 -> new int[][] { { -1, 1 }, { 1, 1 }, { -1, -1 }, { 1, -1 } };
                case 5 -> new int[][] { { -1, 1 }, { 1, 1 }, { 0, 0 }, { -1, -1 }, { 1, -1 } };
                default -> new int[][] { { -1, 1 }, { 1, 1 }, { -1, 0 }, { 1, 0 }, { -1, -1 }, { 1, -1 } };
            };
        }
    }

    /** The colours and icons to choose from: tabs of colours over a grid of them, and the icons under it. */
    private final class Locker extends Group {
        private final Label coloursCaption;
        private final Label iconCaption;
        private final List<TabButton> tabs = new ArrayList<>();
        private final Grid grid;
        private final List<EmblemTile> tiles = new ArrayList<>();
        private float tabsBottom;
        private float underlineX;
        private float underlineWidth;
        private boolean underlinePlaced;

        Locker() {
            setTransform(false);
            setTouchable(Touchable.enabled);
            coloursCaption = ui.label(UiTheme.upper(getText("NewCampaign.company.colours")), "hud-caption", 10.5f,
                  SetupColors.MUTED);
            iconCaption = ui.label(UiTheme.upper(getText("NewCampaign.company.icon")), "hud-caption", 10.5f,
                  SetupColors.MUTED);
            for (Label label : new Label[] { coloursCaption, iconCaption }) {
                label.setTouchable(Touchable.disabled);
                addActor(label);
            }
            for (Tab each : Tab.values()) {
                TabButton button = new TabButton(each);
                tabs.add(button);
                addActor(button);
            }
            grid = new Grid();
            addActor(grid);
            for (int i = 0; i < EMBLEMS; i++) {
                EmblemTile tile = new EmblemTile(i);
                tiles.add(tile);
                addActor(tile);
            }
            // Clicks on the locker are the locker's, not the map's under it
            addListener(new ClickListener());
        }

        /** Shows the tabs that hold colours, and the icons offered. */
        void offer() {
            for (TabButton button : tabs) {
                button.setVisible(!swatches.getOrDefault(button.tab, List.of()).isEmpty());
            }
            for (int i = 0; i < tiles.size(); i++) {
                tiles.get(i).setVisible(i < emblems.size());
            }
            place(getX(), getY(), getWidth(), getHeight());
        }

        /** Scrolls the grid to the colours chosen, if the tab shown holds them, and reads what it shows. */
        void reveal() {
            grid.reveal();
        }

        void place(float x, float y, float width, float height) {
            setBounds(MathUtils.round(x), MathUtils.round(y), width, height);
            float inner = width - 2 * LOCKER_PAD;
            coloursCaption.pack();
            coloursCaption.setPosition(LOCKER_PAD, MathUtils.round(height - LOCKER_PAD - coloursCaption.getHeight()));
            float tabTop = coloursCaption.getY() - 10;
            float tabX = LOCKER_PAD;
            for (TabButton button : tabs) {
                if (button.isVisible()) {
                    button.place(tabX, tabTop);
                    tabX += button.getWidth() + TAB_SPACE;
                }
            }
            tabsBottom = tabTop - TAB_HEIGHT;
            if (!underlinePlaced && tabs.get(tab.ordinal()).getWidth() > 0) {
                underlineX = tabs.get(tab.ordinal()).getX();
                underlineWidth = tabs.get(tab.ordinal()).getWidth();
                underlinePlaced = true;
            }
            for (int i = 0; i < tiles.size(); i++) {
                tiles.get(i).setBounds(LOCKER_PAD + i * (EMBLEM + 12), LOCKER_PAD, EMBLEM, EMBLEM);
            }
            iconCaption.pack();
            iconCaption.setPosition(LOCKER_PAD, MathUtils.round(LOCKER_PAD + EMBLEM + 10));
            float gridTop = tabsBottom - 14;
            float gridRoom = gridTop - (iconCaption.getTop() + 22);
            // The grid takes all the room it has, a row cut short at its foot showing there are more
            float gridHeight = Math.max(CELL, gridRoom);
            grid.setBounds(LOCKER_PAD, MathUtils.round(gridTop - gridHeight), inner, gridHeight);
            grid.fit = (gridHeight + CELL_GAP) / (CELL + CELL_GAP);
            grid.rows = Math.max(1, (int) grid.fit);
            grid.reveal();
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
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            paint.rect(batch, SetupColors.PANEL, parentAlpha, x, y, width, height);
            paint.frame(batch, SetupColors.SUBTLE, parentAlpha, x, y, width, height, 1);
            paint.rect(batch, SetupColors.SUBTLE, parentAlpha, x + LOCKER_PAD, y + tabsBottom,
                  width - 2 * LOCKER_PAD, 1);
            paint.rect(batch, UiTheme.MINT, parentAlpha, x + underlineX, y + tabsBottom - 1, underlineWidth, 2);
            super.draw(batch, parentAlpha);
        }
    }

    /** A tab of colours, bright when it is shown. */
    private final class TabButton extends Group {
        private final Tab tab;
        private final Label name;
        private final ClickListener click;
        private float lit;
        private float hover;

        TabButton(Tab tab) {
            this.tab = tab;
            setTransform(false);
            setTouchable(Touchable.enabled);
            name = ui.label(tab.title(), "hud-button", 13, SetupColors.SECOND);
            name.setTouchable(Touchable.disabled);
            addActor(name);
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    show(TabButton.this.tab);
                }
            };
            addListener(click);
        }

        void place(float x, float top) {
            name.pack();
            name.setPosition(0, MathUtils.round(TAB_HEIGHT - 6 - name.getHeight()));
            setBounds(MathUtils.round(x), MathUtils.round(top - TAB_HEIGHT), name.getWidth(), TAB_HEIGHT);
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            lit = SetupColors.ease(lit, CompanyStep.this.tab == tab ? 1 : 0, delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            name.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, Math.max(lit, hover)));
        }
    }

    /** The colours of the tab shown, a few rows at a time; the wheel scrolls it. */
    private final class Grid extends Actor {
        /** The rows shown whole, and the rows there is room for, a part of one included. */
        private int rows = 3;
        private float fit = 3;
        /** The row at the top, and where the grid has eased to on its way there, in rows. */
        private float top;
        private float scroll;
        private int hovered = -1;

        Grid() {
            setTouchable(Touchable.enabled);
            addListener(new InputListener() {
                @Override
                public boolean mouseMoved(InputEvent event, float x, float y) {
                    hovered = at(x, y);
                    Stage stage = getStage();
                    if (stage != null && stage.getScrollFocus() != Grid.this) {
                        stage.setScrollFocus(Grid.this);
                    }
                    return false;
                }

                @Override
                public void exit(InputEvent event, float x, float y, int pointer, @Nullable Actor toActor) {
                    if (pointer == -1) {
                        hovered = -1;
                        Stage stage = getStage();
                        if (stage != null && stage.getScrollFocus() == Grid.this) {
                            stage.setScrollFocus(null);
                        }
                    }
                }

                @Override
                public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                    return button == Input.Buttons.LEFT && at(x, y) >= 0;
                }

                @Override
                public void touchUp(InputEvent event, float x, float y, int pointer, int button) {
                    int index = at(x, y);
                    List<Swatch> shown = swatches.getOrDefault(tab, List.of());
                    if (index >= 0 && index < shown.size()) {
                        choose(shown.get(index));
                    }
                }

                @Override
                public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY) {
                    scrollTo(amountY > 0 ? (float) Math.floor(top + 0.01f) + 1 : (float) Math.ceil(top - 0.01f) - 1);
                    hovered = at(x, y);
                    return true;
                }
            });
        }

        private int count() {
            return swatches.getOrDefault(tab, List.of()).size();
        }

        private float lastTop() {
            return Math.max(0, (count() + COLUMNS - 1) / COLUMNS - fit);
        }

        private void scrollTo(float row) {
            top = MathUtils.clamp(row, 0, lastTop());
            read();
        }

        /** Scrolls to the colours chosen when this tab holds them, else to the top, and reads what it shows. */
        void reveal() {
            List<Swatch> shown = swatches.getOrDefault(tab, List.of());
            int index = colours == null ? -1 : shown.indexOf(colours);
            if (index < 0) {
                scrollTo(top > lastTop() ? 0 : top);
                return;
            }
            int row = index / COLUMNS;
            if (row < top) {
                scrollTo(row);
            } else if (row + 1 > top + fit) {
                scrollTo((float) Math.ceil(row + 1 - fit));
            } else {
                read();
            }
        }

        /** Reads the pictures of the rows shown, and of the rows either side. */
        private void read() {
            List<Swatch> shown = swatches.getOrDefault(tab, List.of());
            int from = Math.max(0, ((int) Math.floor(top) - 1) * COLUMNS);
            int to = Math.min(shown.size(), ((int) Math.ceil(top) + rows + 2) * COLUMNS);
            if (from < to) {
                readSwatches(shown.subList(from, to));
            }
        }

        /** The index of the colours at ({@code x}, {@code y}), or -1 when none are there. */
        private int at(float x, float y) {
            float pitch = CELL + CELL_GAP;
            if (x < 0 || y < 0 || x >= COLUMNS * pitch || y > getHeight()) {
                return -1;
            }
            int column = (int) (x / pitch);
            float down = getHeight() - y + scroll * pitch;
            int row = (int) (down / pitch);
            if (x - column * pitch > CELL || down - row * pitch > CELL) {
                return -1;
            }
            int index = row * COLUMNS + column;
            return index < count() ? index : -1;
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            scroll = SetupColors.ease(scroll, top, delta * 1.5f);
            if (Math.abs(scroll - top) < 0.002f) {
                scroll = top;
            }
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            List<Swatch> shown = swatches.getOrDefault(tab, List.of());
            float x = getX();
            float y = getY();
            float height = getHeight();
            float pitch = CELL + CELL_GAP;
            batch.flush();
            // Room for the chosen cell's frame, which stands out of the cell
            if (clipBegin(x - 3, y - 3, COLUMNS * pitch + 3, height + 6)) {
                int first = Math.max(0, (int) Math.floor(scroll) * COLUMNS);
                int last = Math.min(shown.size(), ((int) Math.ceil(scroll) + rows + 2) * COLUMNS);
                for (int index = first; index < last; index++) {
                    Swatch swatch = shown.get(index);
                    int row = index / COLUMNS;
                    float cellX = x + (index % COLUMNS) * pitch;
                    float cellY = y + height - CELL - (row - scroll) * pitch;
                    Texture texture = picture(swatch);
                    if (texture != null) {
                        paint.image(batch, texture, Color.WHITE, parentAlpha, cellX, cellY, CELL, CELL);
                    } else {
                        paint.rect(batch, SetupColors.PLATE, parentAlpha, cellX, cellY, CELL, CELL);
                    }
                    boolean chosen = swatch.equals(colours);
                    if (chosen) {
                        paint.frame(batch, SetupColors.BASE, parentAlpha, cellX + 2, cellY + 2, CELL - 4, CELL - 4,
                              2);
                        paint.frame(batch, UiTheme.MINT, parentAlpha, cellX - 3, cellY - 3, CELL + 6, CELL + 6, 2);
                    } else if (index == hovered) {
                        paint.frame(batch, UiTheme.TEXT, parentAlpha * 0.8f, cellX - 2, cellY - 2, CELL + 4,
                              CELL + 4, 1);
                    } else {
                        paint.frame(batch, SetupColors.SUBTLE, parentAlpha, cellX, cellY, CELL, CELL, 1);
                    }
                }
                batch.flush();
                clipEnd();
            }
            int allRows = (shown.size() + COLUMNS - 1) / COLUMNS;
            if (allRows > fit) {
                float trackX = x + getWidth() - 3;
                paint.rect(batch, SetupColors.SUBTLE, parentAlpha, trackX, y, 2, height);
                float thumb = Math.max(18, height * fit / allRows);
                float thumbY = y + height - thumb - (height - thumb) * scroll / Math.max(0.01f, allRows - fit);
                paint.rect(batch, SetupColors.SECOND, parentAlpha, trackX, thumbY, 2, thumb);
            }
        }
    }

    /** One of the icons the company can fly. */
    private final class EmblemTile extends Actor {
        private final int index;
        private final ClickListener click;
        private float hover;

        EmblemTile(int index) {
            this.index = index;
            setTouchable(Touchable.enabled);
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (EmblemTile.this.index < emblems.size()) {
                        choose(emblems.get(EmblemTile.this.index));
                    }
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
            if (index >= emblems.size()) {
                return;
            }
            Emblem shown = emblems.get(index);
            float x = getX();
            float y = getY();
            float size = getWidth();
            boolean chosen = shown.equals(emblem);
            paint.rect(batch, SetupColors.HOVER, parentAlpha * Math.max(hover, chosen ? 1 : 0), x, y, size, size);
            Texture texture = picture(shown);
            if (texture != null) {
                paint.image(batch, texture, Color.WHITE, parentAlpha, x + 4, y + 4, size - 8, size - 8);
            }
            if (chosen) {
                paint.frame(batch, UiTheme.MINT, parentAlpha, x - 3, y - 3, size + 6, size + 6, 2);
            } else {
                paint.frame(batch, SetupColors.mix(SetupColors.SUBTLE, UiTheme.TEXT, hover * 0.6f), parentAlpha, x,
                      y, size, size, 1);
            }
        }
    }

    /** The 'Mek in the company's colours on a board hex; a drag turns it, and it spins on when let go. */
    private final class Viewer extends Actor {
        private float turn = START_TURN;
        private float spin;
        private boolean held;
        private float lastX;
        private float lastDrag;

        Viewer() {
            setTouchable(Touchable.enabled);
            addListener(new InputListener() {
                @Override
                public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                    if (pointer != 0 || button != Input.Buttons.LEFT) {
                        return false;
                    }
                    held = true;
                    spin = 0;
                    lastX = x;
                    return true;
                }

                @Override
                public void touchDragged(InputEvent event, float x, float y, int pointer) {
                    float moved = x - lastX;
                    lastX = x;
                    turn -= moved * DRAG_TURN;
                    lastDrag = moved * DRAG_TURN;
                }

                @Override
                public void touchUp(InputEvent event, float x, float y, int pointer, int button) {
                    held = false;
                    float delta = Math.max(1 / 120f, com.badlogic.gdx.Gdx.graphics.getDeltaTime());
                    spin = MathUtils.clamp(-lastDrag / delta, -720, 720);
                    lastDrag = 0;
                }
            });
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            if (held) {
                lastDrag *= (float) Math.exp(-delta * 12);
                return;
            }
            turn += spin * delta;
            spin *= (float) Math.exp(-delta * SPIN_DECAY);
            if (Math.abs(spin) < 1) {
                spin = 0;
            }
            turn = ((turn % 360) + 540) % 360 - 180;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            TextureRegion region = drawn;
            if (region == null) {
                return;
            }
            float width = getWidth();
            float height = getHeight();
            // A pool of shadow to set the hex down on
            paint.spot(batch, SetupColors.BASE, parentAlpha * 0.55f, getX() + width * 0.1f, getY() + height * 0.1f,
                  width * 0.8f, height * 0.7f);
            batch.setBlendFunction(GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);
            batch.setColor(parentAlpha, parentAlpha, parentAlpha, parentAlpha);
            batch.draw(region, getX(), getY(), width, height);
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            batch.setColor(Color.WHITE);
        }
    }
}
