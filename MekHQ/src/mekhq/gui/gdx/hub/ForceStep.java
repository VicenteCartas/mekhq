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
import static mekhq.utilities.MHQInternationalization.isResourceKeyValid;

import java.io.File;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.FloatArray;
import jakarta.annotation.Nullable;
import megamek.client.ratgenerator.FactionRecord;
import megamek.client.ratgenerator.ForceDescriptor;
import megamek.client.ratgenerator.RATGenerator;
import megamek.client.ui.clientGUI.boardview.gpu.GpuMeeplePreview;
import megamek.client.ui.clientGUI.boardview.gpu.GpuMeepleTable;
import megamek.client.ui.gdx.UiButton;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiSelect;
import megamek.client.ui.gdx.UiTheme;
import megamek.common.board.Coords;
import megamek.common.icons.Camouflage;
import megamek.common.units.Entity;
import megamek.common.units.UnitType;
import megamek.logging.MMLogger;
import mekhq.campaign.universe.commandGeneration.CommandGenerationOptions;
import mekhq.campaign.universe.enums.ForceNamingMethod;

/**
 * The new-campaign flow's sixth step: the force the company starts with. The faction's force generator rolls a force
 * to the kind, size, equipment and crews chosen on the left, and it stands on a table of hexes in the middle, a piece
 * for each unit; the order of battle on the right names what is chosen, and removes or rerolls it. A click on the
 * table chooses the unit under it, a double click frames its formation, and the wheel zooms from the whole force down
 * to the formation under the pointer. The force may be left empty, and the campaign then starts with none.
 *
 * <p>The descriptors the generator rolls are read and changed on one worker only; the page reads what the worker
 * publishes of them, and keeps its choice by descriptor, as a new reading has new nodes.</p>
 */
final class ForceStep extends Group {
    private static final MMLogger LOGGER = MMLogger.create(ForceStep.class);

    private static final String PIECES = "data/images/force/Pieces";
    private static final float MARGIN = SetupLayout.MARGIN;
    /** Where the page's content starts below the stage's top. */
    private static final float TOP = 172;
    private static final float RAIL_WIDTH = 316;
    private static final float PANEL_WIDTH = 332;
    /** The row under the order of battle where the formations' names are chosen. */
    private static final float NAMES_ROW = 34;
    private static final float RAIL_GAP = 32;
    private static final float PANEL_GAP = 24;
    /** The row over the table for the way in and the zoom. */
    private static final float CRUMBS = 44;
    private static final float CRUMB_HEIGHT = 26;
    private static final float TILE_GAP = 6;
    private static final float TILE_LEAST = 48;
    private static final float TILE_MOST = 74;
    private static final float CAPTION = 22;
    private static final float SECTION = 16;
    /** The tile height below which the rail closes its captions and sections up to keep its tiles legible. */
    private static final float TILE_SNUG = 60;
    private static final float CAPTION_SNUG = 18;
    private static final float SECTION_SNUG = 10;
    private static final float SWITCH_HEIGHT = 40;
    private static final float LETTER_HEIGHT = 40;
    private static final float ROLL_HEIGHT = 56;
    private static final float CLEAR_HEIGHT = 28;
    private static final float PAD = 18;
    private static final float ROW = 24;
    private static final float INDENT = 12;
    /** The room for the chevron that opens or closes a formation in the order of battle. */
    private static final float FOLD_ROOM = 14;
    private static final float FOLD = 12;
    /** The room the order of battle leaves its scroll bar when it overflows. */
    private static final float SCROLL_ROOM = 12;
    /** The ring a row leaves behind or takes along by, and the room it takes. */
    private static final float RING_ROOM = 22;
    private static final float BUTTON_HEIGHT = 34;
    private static final float TOTALS_HEIGHT = 58;
    private static final float FADED = 0.3f;
    private static final float NAME_SIZE = 26;
    private static final float CHEVRON = 30;
    private static final float NAME_LEAST = 17;
    /** How much shallower the table looks than it is, seen from the table's camera, and the pieces standing on it. */
    private static final float FORESHORTENING = 0.68f;
    private static final float ROLL_TIME = 0.32f;
    /** The largest size a force is rolled at unless the player asks for larger: a battalion, or a Clan trinary. */
    private static final int LARGEST_DEFAULT = 5;
    private static final int PIECE_WIDTH = 96;
    private static final Color CARD_HOVER = new Color(28 / 255f, 36 / 255f, 38 / 255f, 0.95f);
    private static final Color ROLL_FILL = new Color(UiTheme.MINT.r, UiTheme.MINT.g, UiTheme.MINT.b, 0.1f);

    /**
     * What the worker publishes: the menu, the order the last formation was rolled to and the formation itself when
     * it is new, the force's reading and its pieces.
     */
    private record Snapshot(ForceChoices.Menu menu, boolean clan, @Nullable ForceChoices.Order rolled,
          @Nullable ForceDescriptor added, @Nullable ForceRoster roster,
          Map<ForceDescriptor, GpuMeeplePreview.Token> tokens) {}

    private final UiKit ui;
    private final SetupPaint paint;
    private final SetupImages images;
    private final GpuMeepleTable table;
    private final Runnable changed;
    private final Label heading;
    private final Label subtitle;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "New campaign force");
        thread.setDaemon(true);
        return thread;
    });
    private final Worker worker = new Worker();
    private final AtomicReference<Snapshot> published = new AtomicReference<>();
    private final AtomicInteger pending = new AtomicInteger();

    private final Map<String, Texture> pieces = new HashMap<>();
    private final Set<String> piecesAsked = new HashSet<>();

    // The rail
    private final Group rail = new Group();
    private final Label typeCaption;
    private final Label sizeCaption;
    private final Label weightCaption;
    /** The room a caption and the space after a section take, closer when the rail is short. */
    private float captionStep = CAPTION;
    private float sectionStep = SECTION;
    private final Label equipmentCaption;
    private final Label crewsCaption;
    private final List<Tile> typeTiles = new ArrayList<>();
    private final List<Tile> sizeTiles = new ArrayList<>();
    private final List<Tile> weightTiles = new ArrayList<>();
    private final List<Tile> ratingTiles = new ArrayList<>();
    private final List<Tile> crewTiles = new ArrayList<>();
    private final Switch detachments;
    private final RollButton rollButton;
    private final UiButton clear;

    // The table
    private final Viewer viewer = new Viewer();
    private final Group tags = new Group();
    private final List<Tag> tagList = new ArrayList<>();
    private final Group crumbs = new Group();
    private final Label empty;

    // The order of battle
    private final Panel panel;

    private @Nullable ForceChoices.Menu menu;
    private boolean clan;
    private String type = "";
    private String size = "";
    private @Nullable String rating;
    private @Nullable Integer weight;
    private int experience = ForceChoices.REGULAR;
    private boolean attachments = true;
    private ForceNamingMethod naming = new CommandGenerationOptions().getForceNamingMethod();
    private @Nullable ForceChoices.Order rolled;
    private @Nullable ForceRoster roster;
    private Map<ForceDescriptor, GpuMeeplePreview.Token> tokens = Map.of();
    private @Nullable ForceLayout layout;
    private float layoutAspect;
    private @Nullable ForceDescriptor selectedKey;
    private @Nullable ForceRoster.Node selected;
    private @Nullable ForceRoster.Node focus;
    private int zoom;
    /** The formations the player opened or closed in the order of battle; the rest as {@link ForceLayout#open}. */
    private final Map<ForceDescriptor, Boolean> opened = new IdentityHashMap<>();
    private boolean dirty;
    private @Nullable Rectangle framedRect;
    private @Nullable TextureRegion drawn;
    private float scale = 1;

    ForceStep(UiKit ui, SetupPaint paint, SetupImages images, GpuMeepleTable table, Runnable changed) {
        this.ui = ui;
        this.paint = paint;
        this.images = images;
        this.table = table;
        this.changed = changed;
        setTransform(false);
        heading = ui.label(UiTheme.upper(getText("NewCampaign.force.heading")), "hud-heading", 40, UiTheme.TEXT);
        subtitle = ui.label("", "hud-body", 16, SetupColors.SECOND);
        for (Label label : new Label[] { heading, subtitle }) {
            label.setTouchable(Touchable.disabled);
            addActor(label);
        }

        addActor(viewer);
        tags.setTransform(false);
        tags.setTouchable(Touchable.disabled);
        addActor(tags);
        empty = ui.label(getText("NewCampaign.force.empty"), "hud-body", 16, SetupColors.MUTED);
        empty.setAlignment(Align.center);
        empty.setWrap(true);
        empty.setTouchable(Touchable.disabled);
        addActor(empty);
        crumbs.setTransform(false);
        addActor(crumbs);

        rail.setTransform(false);
        addActor(rail);
        typeCaption = caption("NewCampaign.force.unitType");
        sizeCaption = caption("NewCampaign.force.size");
        weightCaption = caption("NewCampaign.force.weight");
        equipmentCaption = caption("NewCampaign.force.equipment");
        crewsCaption = caption("NewCampaign.force.crews");
        detachments = new Switch();
        rail.addActor(detachments);
        for (int crew = ForceChoices.GREEN; crew <= ForceChoices.ELITE; crew++) {
            int level = crew;
            Tile tile = new Tile(getText("NewCampaign.force.crew." + crew), List.of(), level + 1, Face.NAME, null,
                  () -> experience == level, () -> experience = level);
            crewTiles.add(tile);
            rail.addActor(tile);
        }
        rollButton = new RollButton();
        rail.addActor(rollButton);
        clear = ui.button("button-quiet" + UiTheme.COMPACT, "cancel", ui.cased("button",
              getText("NewCampaign.force.clear")), null);
        UiKit.size(clear.getLabel(), UiTheme.CAPS_FONT, 12);
        UiKit.onChange(clear, this::clearTable);
        rail.addActor(clear);

        panel = new Panel();
        addActor(panel);
        refresh();
    }

    private Label caption(String key) {
        Label label = ui.label(UiTheme.upper(getText(key)), "hud-caption", 11, SetupColors.MUTED);
        label.setTouchable(Touchable.disabled);
        rail.addActor(label);
        return label;
    }

    private UiButton button(Group parent, String style, String icon, String text) {
        UiButton button = ui.button(style + UiTheme.COMPACT, icon, ui.cased("button", text), null);
        UiKit.size(button.getLabel(), UiTheme.CAPS_FONT, 12);
        parent.addActor(button);
        return button;
    }

    // region Asking the worker

    /**
     * Offers the force to the company of faction {@code code} in {@code year}, named {@code name} and painted in
     * {@code camouflage}: a new faction or year rolls a new force in place of the old, a new name or paint shows the
     * one on the table anew.
     */
    void offer(@Nullable String code, int year, String name, @Nullable Camouflage camouflage) {
        int crews = experience;
        boolean attached = attachments;
        submit(() -> worker.offer(code, year, name, camouflage, crews, attached));
    }

    /** Rolls a formation to the choices made and adds it to the force on the table. */
    void roll() {
        ForceChoices.Order order = order();
        if (order == null) {
            return;
        }
        rollButton.roll();
        submit(() -> worker.roll(order));
    }

    /** Rolls the largest plain formation of each of {@code kinds} and adds them to the force, for the snapshots. */
    void rollLargest(List<String> kinds) {
        int crews = experience;
        for (String kind : kinds) {
            submit(() -> worker.rollLargest(kind, crews));
        }
    }

    private void clearTable() {
        submit(worker::clear);
    }

    /** Names the force's formations by {@code method}. */
    private void rename(ForceNamingMethod method) {
        if (method != naming) {
            naming = method;
            submit(() -> worker.rename(method));
            changed.run();
        }
    }

    private void submit(Runnable job) {
        pending.incrementAndGet();
        executor.execute(() -> {
            try {
                job.run();
            } catch (RuntimeException ex) {
                LOGGER.error("Could not change the new campaign's force", ex);
            } finally {
                pending.decrementAndGet();
            }
        });
    }

    private @Nullable ForceChoices.Order order() {
        if (menu == null || type.isEmpty()) {
            return null;
        }
        return new ForceChoices.Order(type, size, rating, weight, experience, attachments);
    }

    private void chooseType(String token) {
        if (token.equals(type)) {
            return;
        }
        type = token;
        if (weight != null && !ForceChoices.weights(token).contains(weight)) {
            weight = null;
        }
        String asked = size;
        String rated = rating;
        refresh();
        submit(() -> worker.choose(token, asked, rated));
    }

    private void chooseSize(String token) {
        if (token.equals(size)) {
            return;
        }
        size = token;
        String kind = type;
        String rated = rating;
        refresh();
        submit(() -> worker.choose(kind, token, rated));
    }

    private void reroll() {
        if (selected != null) {
            ForceDescriptor node = selected.descriptor;
            submit(() -> worker.reroll(node));
        }
    }

    private void include(ForceRoster.Node node, boolean along) {
        ForceDescriptor descriptor = node.descriptor;
        submit(() -> worker.include(descriptor, along));
    }

    /** The force's own, on the worker: the faction and year rolled for, the tree rolled and what is read of it. */
    private final class Worker {
        private @Nullable String faction;
        private int year = Integer.MIN_VALUE;
        private @Nullable ForceChoices.Menu menu;
        private boolean clan;
        /** The formations rolled, in the order they were, and the force over them. */
        private final List<ForceDescriptor> formations = new ArrayList<>();
        private @Nullable ForceDescriptor root;
        private @Nullable ForceDescriptor added;
        private String name = "";
        private ForceNamingMethod naming = new CommandGenerationOptions().getForceNamingMethod();
        private @Nullable Camouflage camouflage;
        /** Each design's piece in the paint offered, by chassis and model; empty where it could not be drawn. */
        private final Map<String, Optional<GpuMeeplePreview.Token>> drawnPieces = new HashMap<>();
        private final Map<Entity, Integer> battleValues = new IdentityHashMap<>();
        private @Nullable ForceChoices.Order rolled;
        private @Nullable ForceRoster roster;
        private Map<ForceDescriptor, GpuMeeplePreview.Token> tokens = Map.of();

        void offer(@Nullable String code, int year, String name, @Nullable Camouflage camouflage, int crews,
              boolean attached) {
            String key = ForceChoices.faction(code, year);
            boolean repaint = !Objects.equals(camouflage, this.camouflage);
            if (repaint) {
                this.camouflage = camouflage;
                drawnPieces.clear();
            }
            boolean renamed = !name.equals(this.name);
            this.name = name;
            if (!key.equals(faction) || year != this.year) {
                faction = key;
                this.year = year;
                FactionRecord record = RATGenerator.getInstance().getFaction(key);
                clan = record != null && record.isClan();
                menu = capped(ForceChoices.menu(key, year, null, null, null));
                formations.clear();
                battleValues.clear();
                roll(new ForceChoices.Order(menu.unitType(), menu.size(), menu.rating(), null, crews, attached));
            } else if (repaint || renamed) {
                read();
                publish();
            }
        }

        void choose(String unitType, String asked, @Nullable String rated) {
            if (faction == null) {
                return;
            }
            ForceChoices.Menu next = ForceChoices.menu(faction, year, unitType, asked, rated);
            menu = next.size().equals(asked) ? next : capped(next);
            publish();
        }

        void roll(ForceChoices.Order order) {
            if (faction == null) {
                return;
            }
            try {
                ForceDescriptor next = ForceChoices.roll(faction, year, order);
                formations.add(next);
                root = ForceChoices.gather(formations);
                added = next;
                rolled = order;
                read();
            } finally {
                // The menu shows even when the roll fails, so the player can choose another
                publish();
            }
        }

        void rollLargest(String kind, int crews) {
            if (faction == null) {
                return;
            }
            ForceChoices.Menu offered = ForceChoices.menu(faction, year, kind, null, null);
            String largest = null;
            for (ForceChoices.Option option : offered.sizes()) {
                String token = option.token();
                if (!token.contains("^") && !token.endsWith("+") && !token.endsWith("-")) {
                    largest = token;
                }
            }
            if (largest != null) {
                roll(new ForceChoices.Order(kind, largest, offered.rating(), null, crews, true));
            }
        }

        void reroll(ForceDescriptor node) {
            if (root != null && ForceChoices.reroll(node) > 0) {
                read();
                publish();
            }
        }

        void include(ForceDescriptor node, boolean along) {
            if (root != null) {
                ForceChoices.include(node, along);
                read();
                publish();
            }
        }

        void rename(ForceNamingMethod method) {
            naming = method;
            if (root != null) {
                read();
                publish();
            }
        }

        void clear() {
            formations.clear();
            battleValues.clear();
            root = null;
            rolled = null;
            read();
            publish();
        }

        /** {@code offered} with a size no larger than {@link #LARGEST_DEFAULT}, where one is on offer. */
        private ForceChoices.Menu capped(ForceChoices.Menu offered) {
            if (offered.sizes().isEmpty() || ForceChoices.echelon(offered.size()) <= LARGEST_DEFAULT) {
                return offered;
            }
            String largest = null;
            for (ForceChoices.Option option : offered.sizes()) {
                String token = option.token();
                if (ForceChoices.echelon(token) <= LARGEST_DEFAULT && !token.contains("^") && !token.endsWith("+")
                      && !token.endsWith("-")) {
                    largest = token;
                }
            }
            return largest == null ? offered : ForceChoices.menu(offered.faction(), offered.year(),
                  offered.unitType(), largest, offered.rating());
        }

        private void read() {
            if (root == null) {
                roster = null;
                tokens = Map.of();
                return;
            }
            roster = ForceRoster.read(root, name, battleValues, formations.size() > 1, naming);
            Camouflage paintedIn = camouflage == null ? new Camouflage() : camouflage;
            Map<ForceDescriptor, GpuMeeplePreview.Token> next = new IdentityHashMap<>();
            for (ForceRoster.Node node : roster.units()) {
                Entity entity = node.unit.entity();
                entity.setCamouflage(paintedIn);
                Optional<GpuMeeplePreview.Token> token = drawnPieces.computeIfAbsent(
                      entity.getChassis() + '|' + entity.getModel(), key -> {
                          try {
                              return Optional.ofNullable(GpuMeeplePreview.prepare(entity));
                          } catch (RuntimeException ex) {
                              LOGGER.error("Could not draw the piece of {}", key, ex);
                              return Optional.empty();
                          }
                      });
                token.ifPresent(drawnToken -> next.put(node.descriptor, drawnToken));
            }
            tokens = next;
        }

        private void publish() {
            if (menu != null) {
                published.set(new Snapshot(menu, clan, rolled, added, roster, tokens));
                added = null;
            }
        }
    }

    // endregion Asking the worker

    // region What the flow reads

    /** Whether the faction's menu has been read, so the page has choices to show. */
    boolean ready() {
        return menu != null;
    }

    /** Whether the worker has nothing left to do and the page has taken in all it did. */
    boolean idle() {
        return pending.get() == 0 && published.get() == null;
    }

    /** Whether the page has settled: the worker idle, and the table drawn and still. */
    boolean still() {
        return idle() && (roster == null || drawn != null && !table.moving() && !dirty);
    }

    /** The force as the flow's strip names it: its size, or none. */
    String name() {
        if (roster == null || roster.root.unitsAlong == 0) {
            return getText("NewCampaign.force.noForce");
        }
        ForceRoster.Node shown = roster.root;
        if (roster.gathered) {
            List<ForceRoster.Node> along = roster.root.children.stream().filter(node -> node.unitsAlong > 0)
                  .toList();
            if (along.size() > 1) {
                return MessageFormat.format(getText("NewCampaign.force.formations"), along.size());
            }
            shown = along.get(0);
        }
        return shown.echelonName != null ? shown.echelonName : shown.name;
    }

    /** The force to start the campaign with: the tree rolled, what is left behind marked so; null for none. */
    @Nullable ForceDescriptor chosenForce() {
        return roster == null || roster.root.unitsAlong == 0 ? null : roster.root.descriptor;
    }

    /** How the force's formations are named. */
    ForceNamingMethod chosenNaming() {
        return naming;
    }

    /** An officer at the head of the force, or of one of its formations: the formation, and the officer's name. */
    record Officer(String post, String name) {}

    /** Who leads the force as rolled: its commander, then each formation's that goes along, as the order runs. */
    List<Officer> chain() {
        List<Officer> chain = new ArrayList<>();
        if (chosenForce() == null) {
            return chain;
        }
        officer(roster.root, chain);
        for (ForceRoster.Node child : roster.root.children) {
            if (!child.isUnit() && child.along != ForceRoster.Along.NONE) {
                officer(child, chain);
            }
        }
        return chain;
    }

    private static void officer(ForceRoster.Node node, List<Officer> into) {
        if (node.commander != null) {
            into.add(new Officer(node.name, node.title == null ? node.commander : node.title + ' ' + node.commander));
        }
    }

    /** The units that go along, ships included; none when nothing does. */
    List<Entity> chosenUnits() {
        List<Entity> units = new ArrayList<>();
        if (chosenForce() != null) {
            for (ForceRoster.Node node : roster.units()) {
                if (node.along != ForceRoster.Along.NONE && node.descriptor.isIncluded()) {
                    units.add(node.unit.entity());
                }
            }
        }
        return units;
    }

    /**
     * Zooms in a step toward the formation of the unit at {@code x}, {@code y} on the table, choosing that formation
     * unless what is chosen is in it; elsewhere, or zooming out, as {@link #zoom(int)}.
     */
    private void zoomAt(float x, float y, int by) {
        Object key = by > 0 && layout != null ? table.pick(x * scale, y * scale) : null;
        ForceRoster.Node unit = key instanceof ForceDescriptor descriptor && layout != null
              ? layout.node(descriptor) : null;
        if (unit == null || selected == null) {
            zoom(by);
            return;
        }
        List<ForceRoster.Node> chain = ForceLayout.chain(unit);
        int next = MathUtils.clamp(zoom + by, 0, chain.size() - 1);
        if (next == zoom) {
            return;
        }
        zoom = next;
        ForceRoster.Node framed = chain.get(zoom);
        for (ForceRoster.Node node = selected; node != null; node = node.parent) {
            if (node == framed) {
                restate();
                return;
            }
        }
        select(framed);
    }

    /** Zooms in a step, or out when {@code by} is negative. */
    void zoom(int by) {
        if (selected == null) {
            return;
        }
        List<ForceRoster.Node> chain = ForceLayout.chain(selected);
        int next = MathUtils.clamp(zoom + by, 0, chain.size() - 1);
        if (next == zoom) {
            return;
        }
        zoom = next;
        ForceRoster.Node framed = chain.get(zoom);
        if (selected.depth < framed.depth) {
            // Zooming past the choice takes it along, so what is framed is always what is chosen or holds it
            select(framed);
        } else {
            restate();
        }
    }

    // endregion What the flow reads

    // region Table

    /**
     * Takes in what the worker published and draws the table at {@code scale} pixels to the stage unit; on the GPU
     * thread before the stage is drawn. Hidden, it draws all the same while the table changes, so the pieces are
     * ready when the page shows.
     */
    void renderTable(float scale) {
        this.scale = scale;
        Snapshot snapshot = published.getAndSet(null);
        if (snapshot != null) {
            adopt(snapshot);
        }
        float width = viewer.getWidth();
        float height = viewer.getHeight();
        if (width <= 0 || height <= 0 || roster == null || layout == null) {
            return;
        }
        if (Math.abs(width / height / layoutAspect - 1) > 0.05f) {
            relayout();
        }
        frameFocus();
        if (dirty || drawn == null || table.moving()) {
            TextureRegion region = table.render(MathUtils.round(width * scale), MathUtils.round(height * scale));
            if (region != null) {
                drawn = region;
                dirty = false;
            }
        }
    }

    private void adopt(Snapshot snapshot) {
        if (snapshot.menu() != menu) {
            menu = snapshot.menu();
            clan = snapshot.clan();
            type = menu.unitType();
            size = menu.size();
            rating = menu.rating();
            if (weight != null && !ForceChoices.weights(type).contains(weight)) {
                weight = null;
            }
            buildRail();
        }
        rolled = snapshot.rolled();
        if (snapshot.added() != null) {
            // The new formation is chosen, and the whole force framed so it shows where it joined
            selectedKey = snapshot.added();
            zoom = 0;
        }
        if (snapshot.roster() != roster) {
            roster = snapshot.roster();
            tokens = snapshot.tokens();
            relayout();
        }
        refresh();
        changed.run();
    }

    private void relayout() {
        if (roster == null) {
            opened.clear();
            layout = null;
            selected = null;
            focus = null;
            framedRect = null;
            drawn = null;
            table.show(List.of());
            restate();
            return;
        }
        float width = viewer.getWidth();
        float height = viewer.getHeight();
        layoutAspect = width > 0 && height > 0 ? width / height : 1.6f;
        layout = new ForceLayout(roster, layoutAspect * FORESHORTENING);
        ForceRoster.Node chosen = layout.node(selectedKey);
        if (chosen == null) {
            chosen = roster.root;
            zoom = 0;
        }
        selected = chosen;
        selectedKey = chosen.descriptor;
        List<GpuMeepleTable.Piece> placed = new ArrayList<>();
        for (ForceRoster.Node unit : roster.units()) {
            Coords hex = layout.hex(unit);
            if (hex != null) {
                placed.add(new GpuMeepleTable.Piece(unit.descriptor, tokens.get(unit.descriptor), hex));
            }
        }
        table.show(placed);
        restate();
    }

    private void select(ForceRoster.Node node) {
        for (ForceRoster.Node along = node.parent; along != null; along = along.parent) {
            // The way in to the choice opens, so it shows in the order of battle
            if (Boolean.FALSE.equals(opened.get(along.descriptor))) {
                opened.remove(along.descriptor);
            }
        }
        selected = node;
        selectedKey = node.descriptor;
        restate();
    }

    /** Shows the choice and the zoom on the table, and in the page round it. */
    private void restate() {
        if (selected != null && roster != null) {
            List<ForceRoster.Node> chain = ForceLayout.chain(selected);
            zoom = MathUtils.clamp(zoom, 0, chain.size() - 1);
            focus = chain.get(zoom);
            Set<ForceRoster.Node> within = new HashSet<>();
            if (selected.depth > focus.depth) {
                within.addAll(selected.units());
            }
            for (ForceRoster.Node unit : roster.units()) {
                table.state(unit.descriptor, unit.along == ForceRoster.Along.NONE ? FADED : 1, within.contains(unit));
            }
        } else {
            focus = null;
        }
        dirty = true;
        refreshTags();
        refreshCrumbs();
        panel.refresh();
        refresh();
    }

    /** Frames what is in focus, with room round it for its name and the pieces' height. */
    private void frameFocus() {
        if (layout == null || focus == null) {
            return;
        }
        Rectangle world = layout.world(focus);
        if (world == null) {
            world = layout.world(roster.root);
        }
        if (world == null) {
            return;
        }
        float hexWidth = GpuMeepleTable.hexWidth();
        float hexHeight = GpuMeepleTable.hexHeight();
        Rectangle padded = new Rectangle(world.x - 0.3f * hexWidth, world.y - 0.55f * hexHeight,
              world.width + 0.6f * hexWidth, world.height + 0.75f * hexHeight);
        if (!padded.equals(framedRect)) {
            table.frame(padded, framedRect != null);
            framedRect = padded;
            dirty = true;
        }
    }

    private void tableClicked(float x, float y, int taps) {
        if (selected == null || focus == null || layout == null) {
            return;
        }
        if (taps > 1) {
            ForceRoster.Node formation = ForceLayout.formation(selected) ? selected : selected.parent;
            if (formation != null && formation.depth != zoom) {
                zoom = formation.depth;
                restate();
            }
            return;
        }
        Object key = table.pick(x * scale, y * scale);
        ForceRoster.Node unit = key instanceof ForceDescriptor descriptor ? layout.node(descriptor) : null;
        select(unit == null ? focus : unit);
    }

    /** The names under the parts of what is framed, or under it when it has none. */
    private void refreshTags() {
        tags.clearChildren();
        tagList.clear();
        if (focus == null || layout == null) {
            return;
        }
        List<ForceRoster.Node> named = new ArrayList<>();
        for (ForceRoster.Node child : focus.children) {
            if (ForceLayout.formation(child) && layout.world(child) != null) {
                named.add(child);
            }
        }
        if (named.isEmpty()) {
            named.add(focus);
        }
        for (ForceRoster.Node node : named) {
            Rectangle world = layout.world(node);
            if (world == null) {
                continue;
            }
            Tag tag = new Tag(node, world);
            tagList.add(tag);
            tags.addActor(tag.name);
            tags.addActor(tag.value);
        }
    }

    /** A formation's name and battle value, under its pieces on the table. */
    private final class Tag {
        final Label name;
        final Label value;
        final Vector3 anchor;
        final Vector3 left;
        final Vector3 right;
        final float natural;

        Tag(ForceRoster.Node node, Rectangle world) {
            boolean some = node.along == ForceRoster.Along.SOME;
            boolean none = node.along == ForceRoster.Along.NONE;
            name = ui.label(UiTheme.upper(node.name), "hud-caption", 12, none ? SetupColors.DIM : UiTheme.TEXT);
            value = ui.label(some ? getFormattedText("NewCampaign.force.some", node.unitsAlong, node.units)
                  : getFormattedText("NewCampaign.force.bvValue", node.bvAlong), "hud-body", 12,
                  some ? UiTheme.AMBER : SetupColors.MUTED);
            name.pack();
            name.setEllipsis(true);
            natural = name.getWidth();
            value.pack();
            float top = GpuMeepleTable.center(new Coords(0, 0)).z;
            anchor = new Vector3(world.x + world.width / 2, world.y, top);
            // A tag may take its formation's width and some of the room between it and the next
            float gap = GpuMeepleTable.hexWidth() * 0.3f;
            left = new Vector3(world.x - gap / 2, world.y, top);
            right = new Vector3(world.x + world.width + gap / 2, world.y, top);
        }

        void place() {
            Vector3 at = drawn == null ? null : table.project(anchor);
            boolean shown = at != null;
            name.setVisible(shown);
            value.setVisible(shown);
            if (!shown) {
                return;
            }
            Vector3 from = table.project(left);
            Vector3 to = table.project(right);
            float room = from == null || to == null ? Float.MAX_VALUE : (to.x - from.x) / scale;
            boolean valued = natural + 8 + value.getWidth() <= room;
            value.setVisible(valued);
            name.setWidth(Math.min(natural, room));
            float width = valued ? natural + 8 + value.getWidth() : name.getWidth();
            float x = viewer.getX() + at.x / scale - width / 2;
            float y = viewer.getY() + at.y / scale - 14 - name.getHeight();
            name.setPosition(MathUtils.round(x), MathUtils.round(y));
            value.setPosition(MathUtils.round(x + name.getWidth() + 8), MathUtils.round(y + (name.getHeight()
                  - value.getHeight()) / 2));
        }
    }

    /** The way in to the choice over the table, each step a click back out; and the zoom's steps at its right. */
    private void refreshCrumbs() {
        crumbs.clearChildren();
        if (selected == null) {
            return;
        }
        List<ForceRoster.Node> path = new ArrayList<>();
        for (ForceRoster.Node node = selected; node != null; node = node.parent) {
            path.addFirst(node);
        }
        for (int i = 0; i < path.size(); i++) {
            ForceRoster.Node node = path.get(i);
            boolean last = i == path.size() - 1;
            if (i > 0) {
                Actor chevron = ui.icon("chevron-right", 16, SetupColors.MUTED);
                chevron.setSize(16, 16);
                chevron.setTouchable(Touchable.disabled);
                crumbs.addActor(chevron);
            }
            Label crumb = ui.label(UiTheme.upper(node.isUnit() ? node.unit.design() : node.name), "hud-caption",
                  14, last ? UiTheme.TEXT : SetupColors.MUTED);
            crumb.pack();
            if (!last) {
                crumb.addListener(new ClickListener() {
                    @Override
                    public void clicked(InputEvent event, float x, float y) {
                        // A step back out chooses what it names and frames it whole
                        zoom = Math.max(0, ForceLayout.chain(node).indexOf(node));
                        select(node);
                    }

                    @Override
                    public void enter(InputEvent event, float x, float y, int pointer, Actor fromActor) {
                        super.enter(event, x, y, pointer, fromActor);
                        crumb.setColor(UiTheme.TEXT);
                    }

                    @Override
                    public void exit(InputEvent event, float x, float y, int pointer, Actor toActor) {
                        super.exit(event, x, y, pointer, toActor);
                        crumb.setColor(SetupColors.MUTED);
                    }
                });
            }
            crumbs.addActor(crumb);
        }
        placeCrumbs();
    }

    private void placeCrumbs() {
        float right = viewer.getX() + viewer.getWidth();
        float y = viewer.getY() + viewer.getHeight() + CRUMBS - CRUMB_HEIGHT - 6;
        float room = right - viewer.getX();
        // The way in drops its outermost steps when there is no room for them all
        Actor[] parts = crumbs.getChildren().toArray(Actor.class);
        float total = 0;
        int first = parts.length;
        while (first > 0) {
            Actor part = parts[first - 1];
            float width = part.getWidth() + (first < parts.length ? 6 : 0);
            if (total + width > room && first < parts.length) {
                break;
            }
            total += width;
            first--;
        }
        if (first > 0 && first < parts.length && !(parts[first] instanceof Label)) {
            first++;
        }
        if (parts.length > 0 && parts[parts.length - 1] instanceof Label last && last.getWidth() > room) {
            // A name too long for the room left is cut short rather than run under the zoom
            last.setEllipsis(true);
            last.setWidth(Math.max(0, room));
        }
        float at = viewer.getX();
        for (int i = 0; i < parts.length; i++) {
            Actor part = parts[i];
            part.setVisible(i >= first);
            if (i >= first) {
                part.setPosition(MathUtils.round(at), MathUtils.round(y + (CRUMB_HEIGHT - part.getHeight()) / 2));
                at += part.getWidth() + 6;
            }
        }
    }

    /** The table's picture, which chooses by click and zooms by the wheel. */
    private final class Viewer extends Actor {
        Viewer() {
            setTouchable(Touchable.enabled);
            addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    tableClicked(x, y, getTapCount());
                }
            });
            addListener(new InputListener() {
                @Override
                public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY) {
                    if (amountY != 0) {
                        zoomAt(x, y, amountY < 0 ? 1 : -1);
                    }
                    return true;
                }
            });
            UiKit.wheelWhileHovered(this);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            TextureRegion region = drawn;
            if (region == null || roster == null) {
                return;
            }
            float width = getWidth();
            float height = getHeight();
            paint.spot(batch, SetupColors.BASE, parentAlpha * 0.5f, getX() + width * 0.05f, getY() + height * 0.05f,
                  width * 0.9f, height * 0.9f);
            batch.setBlendFunction(GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);
            batch.setColor(parentAlpha, parentAlpha, parentAlpha, parentAlpha);
            batch.draw(region, getX(), getY(), width, height);
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            batch.setColor(Color.WHITE);
        }
    }

    // endregion Table

    // region Pieces

    /** The picture of the pieces at {@code names} under the pieces folder, stacked; null until it is read. */
    private @Nullable Texture piece(List<String> names) {
        if (names.isEmpty()) {
            return null;
        }
        String key = String.join("+", names);
        Texture texture = pieces.get(key);
        if (texture == null && piecesAsked.add(key)) {
            List<File> files = names.stream().map(name -> new File(PIECES, name)).toList();
            if (files.stream().allMatch(File::isFile)) {
                images.load(SetupImages.stacked(files, PIECE_WIDTH), true, List.of(read -> pieces.put(key, read)));
            } else {
                LOGGER.warn("Missing force pieces {}", key);
            }
        }
        return texture;
    }

    /** The pieces a formation of {@code echelon} of {@code unitType} shows: its size over its kind. */
    private List<String> formationPieces(int echelon, boolean augmented, @Nullable Integer unitType) {
        List<String> names = new ArrayList<>();
        names.add(formationPiece(echelon, augmented, clan));
        String kind = typePiece(unitType, 2, clan);
        if (kind != null) {
            names.add(kind);
        }
        return names;
    }

    private List<String> unitPieces(@Nullable Integer unitType, int weightClass) {
        String kind = typePiece(unitType, weightClass, clan);
        return kind == null ? List.of() : List.of(kind);
    }

    /** The piece of a unit of {@code unitType} in {@code weightClass}; null for combined arms. */
    static @Nullable String typePiece(@Nullable Integer unitType, int weightClass, boolean clan) {
        if (unitType == null) {
            return null;
        }
        String weight = weightClass <= 1 ? "L" : weightClass == 2 ? "M" : weightClass == 3 ? "H" : "A";
        String name = switch (unitType) {
            case UnitType.MEK -> (clan ? "BattleMek, Clan (" : "BattleMek (") + weight + ")";
            case UnitType.TANK -> "Main Battle Tank";
            case UnitType.BATTLE_ARMOR -> "Battle Armor (Clan)";
            case UnitType.INFANTRY -> "Infantry";
            case UnitType.PROTOMEK -> "Power Armor (Light)";
            case UnitType.VTOL -> "VTOL";
            case UnitType.NAVAL -> "Naval (Corvette)";
            case UnitType.GUN_EMPLACEMENT -> "Turret (Laser)";
            case UnitType.CONV_FIGHTER -> "Conventional Fighter";
            case UnitType.AEROSPACE_FIGHTER, UnitType.AERO -> "Aerospace (" + ("A".equals(weight) ? "H" : weight)
                  + ")";
            case UnitType.SMALL_CRAFT -> "Conventional Air Transport";
            case UnitType.DROPSHIP -> "DropShip (Spheroid)";
            case UnitType.JUMPSHIP -> "JumpShip";
            case UnitType.WARSHIP -> "WarShip";
            case UnitType.SPACE_STATION -> "Space Station";
            default -> "Transport";
        };
        return "Types/Graphical/" + name + ".png";
    }

    /** The piece of a formation of {@code echelon}, its augmented form where it has one. */
    static String formationPiece(int echelon, boolean augmented, boolean clan) {
        if (clan) {
            String name = switch (Math.max(echelon, 2)) {
                case 2 -> "(01) Point";
                case 3 -> augmented ? "(03) Nova" : "(02) Star";
                case 4 -> augmented ? "(05) SuperNova Binary" : "(04) Binary";
                case 5 -> augmented ? "(07) SuperNova Trinary" : "(06) Trinary";
                case 6 -> "(08) Cluster";
                default -> "(09) Galaxy";
            };
            return "Formations/Clan/" + name + ".png";
        }
        String name = switch (Math.max(echelon, 1)) {
            case 1 -> "(02) Individual";
            case 2 -> augmented ? "(03A) Augmented Team" : "(03) Team";
            case 3 -> augmented ? "(04A) Augmented Lance" : "(04) Lance";
            case 4 -> augmented ? "(05A) Company Task Force" : "(05) Company";
            case 5 -> augmented ? "(06A) Battlegroup" : "(06) Battalion";
            case 6 -> augmented ? "(07A) Augmented Regiment" : "(07) Regiment";
            case 7 -> augmented ? "(08A) Augmented Brigade" : "(08) Brigade";
            default -> "(09) Division";
        };
        return "Formations/Inner Sphere/" + name + ".png";
    }

    private void drawPiece(Batch batch, @Nullable Texture texture, Color color, float alpha, float x, float y,
          float width, float height) {
        if (texture == null) {
            return;
        }
        float fit = Math.min(width / texture.getWidth(), height / texture.getHeight());
        float drawnWidth = texture.getWidth() * fit;
        float drawnHeight = texture.getHeight() * fit;
        paint.image(batch, texture, color, alpha, MathUtils.round(x + (width - drawnWidth) / 2),
              MathUtils.round(y + (height - drawnHeight) / 2), drawnWidth, drawnHeight);
    }

    // endregion Pieces

    // region Rail

    /** Makes the tiles for the kinds, sizes and ratings the faction's menu offers. */
    private void buildRail() {
        for (List<Tile> tiles : List.of(typeTiles, sizeTiles, weightTiles, ratingTiles)) {
            tiles.forEach(Actor::remove);
            tiles.clear();
        }
        if (menu == null) {
            return;
        }
        for (ForceChoices.Option option : menu.unitTypes()) {
            String token = option.token();
            String key = "NewCampaign.force.type." + token;
            String shortName = getText(key);
            if (!isResourceKeyValid(shortName)) {
                shortName = option.name();
            }
            Integer unitType = ForceChoices.unitType(token);
            Tile tile = new Tile(shortName, unitPieces(unitType, 2), 0, Face.NAME, option.name(),
                  () -> type.equals(token), () -> chooseType(token));
            if (unitType == null) {
                // Combined arms has no piece of its own: a 'Mek and battle armour stand for it side by side
                tile.art = unitPieces(UnitType.MEK, 2);
                tile.beside = unitPieces(UnitType.BATTLE_ARMOR, 2);
            }
            typeTiles.add(tile);
            rail.addActor(tile);
        }
        for (ForceChoices.Option option : menu.sizes()) {
            String token = option.token();
            Tile tile = new Tile(option.name(), List.of(), 0, Face.NAME, null, () -> size.equals(token),
                  () -> chooseSize(token));
            tile.sizeToken = token;
            sizeTiles.add(tile);
            rail.addActor(tile);
        }
        List<Integer> weights = new ArrayList<>();
        weights.add(null);
        weights.addAll(ForceChoices.weights(type));
        if (weights.size() > 1) {
            for (Integer weightClass : weights) {
                String key = weightClass == null ? "NewCampaign.force.weight.any"
                      : "NewCampaign.force.weight." + weightClass;
                Tile tile = new Tile(getText(key), List.of(), 0, Face.WORD, null,
                      () -> Objects.equals(weight, weightClass), () -> weight = weightClass);
                weightTiles.add(tile);
                rail.addActor(tile);
            }
        }
        for (ForceChoices.Option option : menu.ratings()) {
            String token = option.token();
            Tile tile = new Tile(token, List.of(), 0, token.length() <= 2 ? Face.MARK : Face.NAME,
                  option.description(),
                  () -> token.equals(rating), () -> rating = token);
            ratingTiles.add(tile);
            rail.addActor(tile);
        }
        place();
    }

    /**
     * Lays out the rail from its top. The tiles take one size for the faction, room kept for every section any kind
     * of unit shows: a kind without one leaves a gap above the roll, and nothing above moves.
     */
    private void placeRail(float top) {
        int typeColumns = columns(typeTiles.size());
        int typeRows = rows(typeTiles.size(), typeColumns);
        int mostSizes = menu == null ? sizeTiles.size() : Math.max(menu.mostSizes(), sizeTiles.size());
        int sizeColumns = columns(mostSizes);
        int sizeRows = Math.max(1, rows(mostSizes, sizeColumns));
        boolean rated = !ratingTiles.isEmpty();
        boolean weighed = !weightTiles.isEmpty();
        int tileRows = typeRows + sizeRows + 1;
        float gaps = TILE_GAP * (Math.max(typeRows - 1, 0) + sizeRows - 1);
        float below = ROLL_HEIGHT + 10 + CLEAR_HEIGHT;
        captionStep = CAPTION;
        sectionStep = SECTION;
        float above = captionStep * 5 + sectionStep * 6 + SWITCH_HEIGHT + 2 * LETTER_HEIGHT + gaps;
        if ((top - MARGIN - above - below) / tileRows < TILE_SNUG) {
            captionStep = CAPTION_SNUG;
            sectionStep = SECTION_SNUG;
            above = captionStep * 5 + sectionStep * 6 + SWITCH_HEIGHT + 2 * LETTER_HEIGHT + gaps;
        }
        float tile = MathUtils.floor(MathUtils.clamp((top - MARGIN - above - below) / tileRows, TILE_LEAST,
              TILE_MOST));

        float y = top;
        y = placeCaption(typeCaption, y);
        y = placeTiles(typeTiles, typeColumns, y, tile) - sectionStep;
        y = placeCaption(sizeCaption, y);
        y = placeTiles(sizeTiles, sizeColumns, y, tile) - sectionStep;
        weightCaption.setVisible(weighed);
        if (weighed) {
            y = placeCaption(weightCaption, y);
            y = placeTiles(weightTiles, weightTiles.size(), y, LETTER_HEIGHT) - sectionStep;
        }
        equipmentCaption.setVisible(rated);
        if (rated) {
            y = placeCaption(equipmentCaption, y);
            y = placeTiles(ratingTiles, ratingTiles.size(), y, LETTER_HEIGHT) - sectionStep;
        }
        y = placeCaption(crewsCaption, y);
        y = placeTiles(crewTiles, crewTiles.size(), y, tile) - sectionStep;
        detachments.setVisible(menu != null && menu.attaches());
        detachments.setBounds(MARGIN, MathUtils.round(y - SWITCH_HEIGHT), RAIL_WIDTH, SWITCH_HEIGHT);

        float rollTop = top - above - tile * tileRows;
        rollButton.setBounds(MARGIN, MathUtils.round(rollTop - ROLL_HEIGHT), RAIL_WIDTH, ROLL_HEIGHT);
        float clearWidth = MathUtils.round(clear.getPrefWidth());
        clear.setBounds(MARGIN - 8, MathUtils.round(rollTop - ROLL_HEIGHT - 10 - CLEAR_HEIGHT), clearWidth,
              CLEAR_HEIGHT);
    }

    /** Four tiles to a row, five where four would take more than three rows. */
    private static int columns(int count) {
        return count > 12 ? 5 : 4;
    }

    private static int rows(int count, int columns) {
        return count == 0 ? 0 : (count + columns - 1) / columns;
    }

    private float placeCaption(Label caption, float top) {
        caption.pack();
        caption.setPosition(MARGIN, MathUtils.round(top - caption.getHeight()));
        return top - captionStep;
    }

    /** Lays {@code tiles} out {@code columns} to a row from {@code top} down; the bottom of the last row. */
    private float placeTiles(List<Tile> tiles, int columns, float top, float height) {
        if (tiles.isEmpty()) {
            return top + sectionStep;
        }
        float width = (RAIL_WIDTH - TILE_GAP * (columns - 1)) / columns;
        float bottom = top;
        for (int i = 0; i < tiles.size(); i++) {
            int column = i % columns;
            int row = i / columns;
            float x = MARGIN + column * (width + TILE_GAP);
            bottom = top - row * (height + TILE_GAP) - height;
            tiles.get(i).place(MathUtils.round(x), MathUtils.round(bottom), MathUtils.round(x + width)
                  - MathUtils.round(x), height);
        }
        return bottom;
    }

    /** How a tile shows its name: small under its piece or marks, a large mark alone, or a word alone. */
    private enum Face {
        NAME, MARK, WORD
    }

    /** A choice on the rail: a piece or a mark over its name, lit when it is chosen. */
    private final class Tile extends Group {
        private final Label label;
        private final Face face;
        private List<String> art;
        /** A second piece drawn beside the first, for a choice one piece does not stand for; empty for none. */
        private List<String> beside = List.of();
        private final List<Actor> chevrons = new ArrayList<>();
        private final BooleanSupplier chosen;
        private final ClickListener click;
        /** A size's token, whose piece shows the kind chosen; null on other tiles. */
        @Nullable String sizeToken;
        private float lit;
        private float hover;

        Tile(String text, List<String> art, int chevronCount, Face face, @Nullable String tip,
              BooleanSupplier chosen, Runnable picked) {
            this.art = art;
            this.face = face;
            this.chosen = chosen;
            setTransform(false);
            label = switch (face) {
                case MARK -> ui.label(text, "hud-heading", 20, SetupColors.SECOND);
                case WORD -> ui.label(text, "hud-body", 14, SetupColors.SECOND);
                case NAME -> ui.label(text, "hud-body", 12, SetupColors.SECOND);
            };
            label.setAlignment(Align.center);
            label.setEllipsis(true);
            label.setTouchable(Touchable.disabled);
            addActor(label);
            for (int i = 0; i < chevronCount; i++) {
                Actor chevron = ui.icon("chevron-up", CHEVRON, SetupColors.SECOND);
                chevron.setSize(CHEVRON, CHEVRON);
                chevron.setTouchable(Touchable.disabled);
                chevrons.add(chevron);
                addActor(chevron);
            }
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    picked.run();
                    refresh();
                }
            };
            addListener(click);
            if (tip != null && !tip.isBlank()) {
                ui.tip(this).getActor().setText(tip);
            }
        }

        void place(float x, float y, float width, float height) {
            setBounds(x, y, width, height);
            label.setWidth(width - 8);
            label.setHeight(label.getPrefHeight());
            if (face != Face.NAME) {
                label.setPosition(4, MathUtils.round((height - label.getHeight()) / 2));
            } else {
                label.setPosition(4, 6);
            }
            float markTop = height - 8;
            float markBottom = label.getHeight() + 10;
            float step = 7;
            float stack = (chevrons.size() - 1) * step + CHEVRON;
            float start = (markTop + markBottom) / 2 + stack / 2 - CHEVRON;
            for (int i = 0; i < chevrons.size(); i++) {
                chevrons.get(i).setPosition(MathUtils.round((width - CHEVRON) / 2), MathUtils.round(start - i * step));
            }
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            lit = SetupColors.ease(lit, chosen.getAsBoolean() ? 1 : 0, delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            float shine = Math.max(lit, hover * 0.6f);
            label.setColor(SetupColors.mix(SetupColors.MUTED, UiTheme.TEXT, shine));
            Color mark = SetupColors.mix(SetupColors.MUTED, lit > 0.5f ? UiTheme.MINT : UiTheme.TEXT, shine);
            for (Actor chevron : chevrons) {
                chevron.setColor(mark);
            }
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
            List<String> shown = sizeToken == null ? art : formationPieces(ForceChoices.echelon(sizeToken),
                  sizeToken.contains("^"), ForceChoices.unitType(type));
            if (!shown.isEmpty()) {
                float artBottom = y + label.getHeight() + 8;
                float artHeight = y + height - 6 - artBottom;
                Color tint = SetupColors.mix(SetupColors.MUTED, UiTheme.TEXT, Math.max(lit, hover * 0.6f));
                if (beside.isEmpty()) {
                    drawPiece(batch, piece(shown), tint, parentAlpha, x + 6, artBottom, width - 12, artHeight);
                } else {
                    float half = (width - 12) / 2;
                    drawPiece(batch, piece(shown), tint, parentAlpha, x + 6, artBottom, half, artHeight);
                    drawPiece(batch, piece(beside), tint, parentAlpha, x + 6 + half, artBottom, half, artHeight);
                }
            }
            paint.frame(batch, SetupColors.mix(SetupColors.SUBTLE, SetupColors.CONTROL, hover), parentAlpha
                  * (1 - lit), x, y, width, height, 1);
            paint.frame(batch, UiTheme.MINT, parentAlpha * lit, x, y, width, height, 2);
            super.draw(batch, parentAlpha);
        }
    }

    /** Whether the force takes along the detachments its faction attaches: a switch with its name. */
    private final class Switch extends Group {
        private final Label label;
        private final ClickListener click;
        private float on = 1;
        private float hover;

        Switch() {
            setTransform(false);
            label = ui.label(getText("NewCampaign.force.detachments"), "hud-body", 14, SetupColors.SECOND);
            label.setTouchable(Touchable.disabled);
            addActor(label);
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    attachments = !attachments;
                    refresh();
                }
            };
            addListener(click);
            ui.tip(this).getActor().setText(getText("NewCampaign.force.detachments.tip"));
        }

        @Override
        public void setBounds(float x, float y, float width, float height) {
            super.setBounds(x, y, width, height);
            label.pack();
            label.setPosition(14, MathUtils.round((height - label.getHeight()) / 2));
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            on = SetupColors.ease(on, attachments ? 1 : 0, delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            label.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, hover));
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            paint.rect(batch, SetupColors.mix(SetupColors.PANEL, CARD_HOVER, hover), parentAlpha, x, y, width,
                  height);
            paint.frame(batch, SetupColors.mix(SetupColors.SUBTLE, SetupColors.CONTROL, hover), parentAlpha, x, y,
                  width, height, 1);
            float trackWidth = 36;
            float trackHeight = 18;
            float trackX = MathUtils.round(x + width - 14 - trackWidth);
            float trackY = MathUtils.round(y + (height - trackHeight) / 2);
            paint.rect(batch, ROLL_FILL, parentAlpha * on, trackX, trackY, trackWidth, trackHeight);
            paint.frame(batch, SetupColors.mix(SetupColors.CONTROL, UiTheme.MINT, on), parentAlpha, trackX, trackY,
                  trackWidth, trackHeight, 1);
            float knob = 10;
            float knobX = trackX + 4 + (trackWidth - 8 - knob) * on;
            paint.rect(batch, SetupColors.mix(SetupColors.MUTED, UiTheme.MINT, on), parentAlpha,
                  MathUtils.round(knobX), trackY + 4, knob, knob);
            super.draw(batch, parentAlpha);
        }
    }

    /**
     * Rolls a formation and adds it to the force: a die and the size it rolls, lit when the choices differ from the
     * last formation rolled.
     */
    private final class RollButton extends Group {
        private final Label label;
        private final ClickListener click;
        private float hover;
        private float urge;
        private float rolling;
        private int face = 6;

        RollButton() {
            setTransform(false);
            label = ui.label("", "hud-heading", 20, UiTheme.TEXT);
            label.setEllipsis(true);
            label.setTouchable(Touchable.disabled);
            addActor(label);
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    ForceStep.this.roll();
                }
            };
            addListener(click);
        }

        void roll() {
            rolling = ROLL_TIME;
        }

        @Override
        public void setBounds(float x, float y, float width, float height) {
            super.setBounds(x, y, width, height);
            fit();
        }

        /** Names the size it rolls, in a smaller hand where the name is long. */
        private void name() {
            String sizeName = "";
            if (menu != null) {
                for (ForceChoices.Option option : menu.sizes()) {
                    if (option.token().equals(size)) {
                        sizeName = option.name();
                    }
                }
            }
            String text = UiTheme.upper(MessageFormat.format(getText("NewCampaign.force.add"), sizeName).trim());
            if (!text.contentEquals(label.getText())) {
                label.setText(text);
                fit();
            }
        }

        private void fit() {
            float room = getWidth() - 64 - 16;
            UiKit.size(label, "hud-heading", 20);
            if (label.getPrefWidth() > room) {
                UiKit.size(label, "hud-heading", 16);
            }
            label.setSize(Math.max(0, room), label.getPrefHeight());
            label.setPosition(64, MathUtils.round((getHeight() - label.getHeight()) / 2));
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            name();
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            ForceChoices.Order order = order();
            urge = SetupColors.ease(urge, order != null && !order.equals(rolled) ? 1 : 0, delta);
            if (pending.get() > 0 && rolling > 0) {
                rolling = Math.max(rolling, 0.06f);
            }
            if (rolling > 0) {
                int before = (int) (rolling / 0.06f);
                rolling = Math.max(0, rolling - delta);
                if ((int) (rolling / 0.06f) != before || rolling == 0) {
                    int next = MathUtils.random(1, 5);
                    face = next >= face ? next + 1 : next;
                }
            }
            label.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, Math.max(urge, hover)));
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            paint.rect(batch, SetupColors.mix(SetupColors.PANEL, CARD_HOVER, hover), parentAlpha, x, y, width,
                  height);
            paint.rect(batch, ROLL_FILL, parentAlpha * urge, x, y, width, height);
            paint.frame(batch, SetupColors.mix(SetupColors.SUBTLE, SetupColors.CONTROL, hover), parentAlpha
                  * (1 - urge), x, y, width, height, 1);
            paint.frame(batch, UiTheme.MINT, parentAlpha * urge, x, y, width, height, 2);
            paint.ticks(batch, UiTheme.MINT, parentAlpha * urge, x - 6, y - 6, width + 12, height + 12, 12, 2);
            float body = 28;
            float left = x + 18;
            float bottom = y + (height - body) / 2;
            Color line = SetupColors.mix(SetupColors.SECOND, UiTheme.MINT, Math.max(urge, hover));
            paint.frame(batch, line, parentAlpha, MathUtils.round(left), MathUtils.round(bottom), body, body, 1.5f);
            float middleX = left + body / 2;
            float middleY = bottom + body / 2;
            float step = 7.5f;
            for (int[] pip : pips(face)) {
                paint.dot(batch, line, parentAlpha, middleX + pip[0] * step, middleY + pip[1] * step, 4.5f, true);
            }
            super.draw(batch, parentAlpha);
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

    // endregion Rail

    // region Order of battle

    /** What is chosen, the force's order of battle, and its totals. */
    private final class Panel extends Group {
        private final Label selectedCaption;
        private final Label parentCaption;
        private final Label name;
        private final Label stats;
        private final Label leaderCaption;
        private final Label leader;
        private final Label skills;
        private final UiButton rerollButton;
        private final UiButton leave;
        private final UiButton take;
        private final Label orderCaption;
        private final Label bvCaption;
        private final Group rows = new Group();
        private final ScrollPane list;
        private final Label[] totalCaptions;
        private final Label[] totals;
        private final Label namesCaption;
        private final UiSelect names;
        private float namesWidth;
        private float listTop;
        private float listBottom;
        private @Nullable Row selectedRow;

        Panel() {
            setTransform(false);
            selectedCaption = label(UiTheme.upper(getText("NewCampaign.force.selected")), "hud-caption", 11,
                  SetupColors.MUTED);
            parentCaption = label("", "hud-caption", 10, SetupColors.MUTED);
            parentCaption.setAlignment(Align.right);
            parentCaption.setEllipsis(true);
            name = label("", "hud-heading", NAME_SIZE, UiTheme.TEXT);
            name.setEllipsis(true);
            stats = label("", "hud-body", 13, SetupColors.MUTED);
            stats.setEllipsis(true);
            leaderCaption = label("", "hud-caption", 10, UiTheme.MINT);
            leader = label("", "hud-body", 15, UiTheme.TEXT);
            leader.setEllipsis(true);
            skills = label("", "hud-body", 12, SetupColors.MUTED);
            rerollButton = button(this, "button-secondary", "die", getText("NewCampaign.force.reroll"));
            UiKit.onChange(rerollButton, ForceStep.this::reroll);
            leave = button(this, "button-secondary", "remove", getText("NewCampaign.force.leave"));
            UiKit.onChange(leave, () -> {
                if (selected != null) {
                    include(selected, false);
                }
            });
            take = button(this, "button-secondary", "add", getText("NewCampaign.force.take"));
            UiKit.onChange(take, () -> {
                if (selected != null) {
                    include(selected, true);
                }
            });
            orderCaption = label(UiTheme.upper(getText("NewCampaign.force.order")), "hud-caption", 11,
                  SetupColors.MUTED);
            bvCaption = label(UiTheme.upper(getText("NewCampaign.force.bv")), "hud-caption", 11, SetupColors.MUTED);
            rows.setTransform(false);
            list = ui.scrollList(rows, true, false);
            list.setFadeScrollBars(false);
            list.setScrollingDisabled(true, false);
            addActor(list);
            String[] keys = { "combatUnits", "combatBv", "people" };
            totalCaptions = new Label[keys.length];
            totals = new Label[keys.length];
            for (int i = 0; i < keys.length; i++) {
                totalCaptions[i] = label(UiTheme.upper(getText("NewCampaign.force." + keys[i])), "hud-caption", 10,
                      SetupColors.MUTED);
                totals[i] = label("", "hud-heading", 24, UiTheme.TEXT);
            }
            namesCaption = label(UiTheme.upper(getText("NewCampaign.force.formationNames")), "hud-caption", 10,
                  SetupColors.MUTED);
            ForceNamingMethod[] methods = ForceNamingMethod.values();
            String[] examples = new String[methods.length];
            for (int i = 0; i < methods.length; i++) {
                examples[i] = methods[i].getExample();
            }
            names = ui.tokenSelectInline(examples);
            // As wide as its widest example, so it stands still whichever is chosen
            for (int i = 0; i < methods.length; i++) {
                names.select(i);
                namesWidth = Math.max(namesWidth, names.getPrefWidth());
            }
            names.select(naming.ordinal());
            UiKit.onChange(names, () -> rename(methods[names.getSelectedIndex()]));
            addActor(names);
        }

        private Label label(String text, String font, float size, Color color) {
            Label label = ui.label(text, font, size, color);
            label.setTouchable(Touchable.disabled);
            addActor(label);
            return label;
        }

        /** Shows what is chosen and the order of battle round it. */
        void refresh() {
            setVisible(roster != null && selected != null);
            if (roster == null || selected == null) {
                rows.clearChildren();
                return;
            }
            ForceRoster.Node node = selected;
            parentCaption.setText(node.parent == null ? "" : UiTheme.upper(node.parent.name));
            ForceRoster.Unit unit = node.unit;
            if (unit != null) {
                name.setText(UiTheme.upper(unit.design()));
                stats.setText(getFormattedText("NewCampaign.force.unitStats", tons(unit.tons()), unit.bv(),
                      unit.crew()));
                leaderCaption.setText(UiTheme.upper(getText("NewCampaign.force.pilot")));
                leader.setText(unit.pilot() == null ? "" : unit.pilot());
                skills.setText(unit.gunnery() < 0 ? "" : getFormattedText("NewCampaign.force.skills", unit.gunnery(),
                      unit.piloting()));
            } else {
                name.setText(UiTheme.upper(node.name));
                stats.setText(node.along == ForceRoster.Along.ALL
                      ? getFormattedText("NewCampaign.force.formationStats", node.units, node.bvAlong)
                      : getFormattedText("NewCampaign.force.formationStatsSome", node.unitsAlong, node.units,
                      node.bvAlong));
                leaderCaption.setText(UiTheme.upper(getText("NewCampaign.force.commander")));
                leader.setText(node.commander == null ? "" : node.commander);
                skills.setText("");
            }
            boolean led = !leader.getText().isEmpty();
            leaderCaption.setVisible(led);
            leader.setVisible(led);
            skills.setVisible(led && skills.getText().length() > 0);
            rerollButton.setDisabled(unit != null && !unit.rerollable());
            leave.setVisible(node.along == ForceRoster.Along.ALL);
            take.setVisible(node.along != ForceRoster.Along.ALL);
            totals[0].setText(String.valueOf(roster.combatUnits));
            totals[1].setText(getFormattedText("NewCampaign.force.number", roster.combatBv));
            totals[2].setText(getFormattedText("NewCampaign.force.number", roster.people));
            buildRows();
            place();
        }

        /** Opens {@code node} in the order of battle when it is closed, else closes it, the list left where it was. */
        void fold(ForceRoster.Node node) {
            if (selected == null || roster == null) {
                return;
            }
            opened.put(node.descriptor, !ForceLayout.open(node, selected, opened));
            float scrolled = list.getScrollY();
            buildRows();
            place();
            list.setScrollY(scrolled);
            list.updateVisualScroll();
        }

        private static String tons(double tons) {
            return tons == Math.rint(tons) ? String.valueOf((long) tons) : String.valueOf(tons);
        }

        /** The formations, and the units of the one chosen or that the unit chosen is in. */
        private void buildRows() {
            rows.clearChildren();
            selectedRow = null;
            for (ForceRoster.Node node : ForceLayout.listed(roster.root, selected, opened)) {
                Row row = new Row(node);
                rows.addActor(row);
                if (node == selected) {
                    selectedRow = row;
                }
            }
        }

        /**
         * Stacks the rows from the top of a list {@code height} tall, clear of the scroll bar when they overflow it;
         * the rows' width.
         */
        private float stackRows(float width, float height) {
            int count = rows.getChildren().size;
            float tall = Math.max(count * ROW, height);
            float rowWidth = count * ROW > height ? width - SCROLL_ROOM : width;
            rows.setSize(width, tall);
            for (int i = 0; i < count; i++) {
                rows.getChildren().get(i).setBounds(0, tall - (i + 1) * ROW, rowWidth, ROW);
            }
            return rowWidth;
        }

        void place() {
            float height = ForceStep.this.getHeight();
            float top = height - TOP;
            float bottom = MARGIN;
            setBounds(ForceStep.this.getWidth() - MARGIN - PANEL_WIDTH, bottom, PANEL_WIDTH, top - bottom);
            float width = PANEL_WIDTH - 2 * PAD;
            float y = getHeight() - PAD;
            selectedCaption.pack();
            selectedCaption.setPosition(PAD, MathUtils.round(y - selectedCaption.getHeight()));
            parentCaption.setSize(width - selectedCaption.getWidth() - 12, parentCaption.getPrefHeight());
            parentCaption.setPosition(PAD + selectedCaption.getWidth() + 12, selectedCaption.getY());
            y -= selectedCaption.getHeight() + 8;
            UiKit.size(name, "hud-heading", NAME_SIZE);
            float natural = name.getPrefWidth();
            if (natural > width) {
                UiKit.size(name, "hud-heading", Math.max(NAME_LEAST, NAME_SIZE * width / natural));
            }
            name.setSize(width, name.getPrefHeight());
            name.setPosition(PAD, MathUtils.round(y - name.getHeight()));
            y -= name.getHeight() + 2;
            stats.setSize(width, stats.getPrefHeight());
            stats.setPosition(PAD, MathUtils.round(y - stats.getHeight()));
            y -= stats.getHeight() + 12;
            if (leader.isVisible()) {
                leaderCaption.pack();
                leaderCaption.setPosition(PAD, MathUtils.round(y - leaderCaption.getHeight()));
                y -= leaderCaption.getHeight() + 2;
                leader.setSize(width, leader.getPrefHeight());
                leader.setPosition(PAD, MathUtils.round(y - leader.getHeight()));
                y -= leader.getHeight();
                if (skills.isVisible()) {
                    skills.pack();
                    skills.setPosition(PAD, MathUtils.round(y - skills.getHeight()));
                    y -= skills.getHeight();
                }
                y -= 12;
            }
            float half = MathUtils.floor((width - 8) / 2);
            rerollButton.setBounds(PAD, MathUtils.round(y - BUTTON_HEIGHT), half, BUTTON_HEIGHT);
            leave.setBounds(PAD + half + 8, MathUtils.round(y - BUTTON_HEIGHT), width - half - 8, BUTTON_HEIGHT);
            take.setBounds(leave.getX(), leave.getY(), leave.getWidth(), BUTTON_HEIGHT);
            y -= BUTTON_HEIGHT + 22;
            orderCaption.pack();
            orderCaption.setPosition(PAD, MathUtils.round(y - orderCaption.getHeight()));
            y -= orderCaption.getHeight() + 6;
            listTop = y;
            float namesY = PAD + TOTALS_HEIGHT + 8;
            namesCaption.pack();
            namesCaption.setPosition(PAD, MathUtils.round(namesY + (NAMES_ROW - namesCaption.getHeight()) / 2));
            names.setSize(Math.min(namesWidth, width - namesCaption.getWidth() - 12), names.getPrefHeight());
            names.setPosition(MathUtils.round(PAD + width - names.getWidth()),
                  MathUtils.round(namesY + (NAMES_ROW - names.getHeight()) / 2));
            listBottom = namesY + NAMES_ROW + 12;
            list.setBounds(PAD, MathUtils.round(listBottom), width, Math.max(0, MathUtils.round(listTop
                  - listBottom)));
            float rowWidth = stackRows(width, list.getHeight());
            bvCaption.pack();
            bvCaption.setPosition(PAD + rowWidth - 8 - bvCaption.getWidth(), orderCaption.getY());
            float column = width / totals.length;
            for (int i = 0; i < totals.length; i++) {
                totals[i].pack();
                totals[i].setPosition(MathUtils.round(PAD + i * column), PAD);
                totalCaptions[i].pack();
                totalCaptions[i].setPosition(MathUtils.round(PAD + i * column), MathUtils.round(PAD
                      + totals[i].getHeight() + 4));
            }
            list.layout();
            if (selectedRow != null) {
                list.scrollTo(0, selectedRow.getY(), width, ROW);
                list.updateVisualScroll();
            }
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            paint.rect(batch, SetupColors.PANEL, parentAlpha, x, y, getWidth(), getHeight());
            paint.frame(batch, SetupColors.SUBTLE, parentAlpha, x, y, getWidth(), getHeight(), 1);
            paint.rect(batch, SetupColors.SUBTLE, parentAlpha, x + PAD, MathUtils.round(y + listBottom - 6),
                  getWidth() - 2 * PAD, 1);
            super.draw(batch, parentAlpha);
        }
    }

    /** A formation or unit in the order of battle: its ring leaves it behind or takes it along, the rest chooses it. */
    private final class Row extends Group {
        private final ForceRoster.Node node;
        private final Label name;
        private final Label count;
        private final Label bv;
        private final ClickListener click;
        private final float indent;
        private final float foldX;
        private final @Nullable Actor fold;
        private float hover;

        Row(ForceRoster.Node node) {
            this.node = node;
            setTransform(false);
            foldX = RING_ROOM + node.depth * INDENT;
            indent = foldX + FOLD_ROOM;
            boolean none = node.along == ForceRoster.Along.NONE;
            boolean chosen = node == selected;
            Color color = none ? SetupColors.DIM : chosen ? UiTheme.TEXT : SetupColors.SECOND;
            name = ui.label(node.isUnit() ? node.unit.design() : node.name, "hud-body", 13, color);
            name.setEllipsis(true);
            count = ui.label(node.isUnit() ? "" : node.along == ForceRoster.Along.SOME
                  ? getFormattedText("NewCampaign.force.some", node.unitsAlong, node.units)
                  : String.valueOf(node.units), "hud-body", 12, node.along == ForceRoster.Along.SOME ? UiTheme.AMBER
                  : SetupColors.MUTED);
            bv = ui.label(getFormattedText("NewCampaign.force.number", node.isUnit() ? node.unit.bv() : node.bvAlong),
                  "hud-body", 13, none ? SetupColors.DIM : chosen ? UiTheme.TEXT : SetupColors.SECOND);
            for (Label label : new Label[] { name, count, bv }) {
                label.setTouchable(Touchable.disabled);
                addActor(label);
            }
            if (ForceLayout.folds(node) && selected != null) {
                fold = ui.icon(ForceLayout.open(node, selected, opened) ? "chevron-down" : "chevron-right", FOLD,
                      SetupColors.MUTED);
                fold.setSize(FOLD, FOLD);
                fold.setTouchable(Touchable.disabled);
                addActor(fold);
            } else {
                fold = null;
            }
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (x < RING_ROOM) {
                        include(node, node.along != ForceRoster.Along.ALL);
                    } else if (fold != null && x >= foldX - 4 && x < indent) {
                        panel.fold(node);
                    } else {
                        // Choosing from the list frames what is chosen, or the formation a unit chosen is in
                        zoom = ForceLayout.framing(node);
                        select(node);
                    }
                }
            };
            addListener(click);
        }

        @Override
        public void setBounds(float x, float y, float width, float height) {
            super.setBounds(x, y, width, height);
            bv.pack();
            bv.setPosition(MathUtils.round(width - 8 - bv.getWidth()), MathUtils.round((height - bv.getHeight()) / 2));
            count.pack();
            count.setPosition(MathUtils.round(width - 72 - count.getWidth()),
                  MathUtils.round((height - count.getHeight()) / 2));
            if (fold != null) {
                fold.setPosition(foldX, MathUtils.round((height - FOLD) / 2));
            }
            float nameX = indent + 30;
            name.setSize(Math.max(0, width - 80 - count.getWidth() - nameX), name.getPrefHeight());
            name.setPosition(nameX, MathUtils.round((height - name.getHeight()) / 2));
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
            boolean chosen = node == selected;
            paint.rect(batch, SetupColors.HOVER, parentAlpha * Math.max(hover, chosen ? 1 : 0), x, y, width,
                  height);
            if (chosen) {
                paint.rect(batch, UiTheme.MINT, parentAlpha, x, y, 3, height);
            }
            float ringX = x + RING_ROOM / 2 + 1;
            float ringY = y + height / 2;
            switch (node.along) {
                case ALL -> paint.dot(batch, UiTheme.MINT, parentAlpha, ringX, ringY, 8, true);
                case SOME -> paint.dot(batch, UiTheme.AMBER, parentAlpha, ringX, ringY, 8, true);
                case NONE -> paint.dot(batch, SetupColors.DIM, parentAlpha, ringX, ringY, 8, false);
            }
            Texture art = piece(node.isUnit() ? unitPieces(node.unit.unitType(), node.unit.weightClass())
                  : formationPieces(node.echelon, node.augmented, node.unitType));
            Color tint = node.along == ForceRoster.Along.NONE ? SetupColors.DIM : chosen ? UiTheme.TEXT
                  : SetupColors.SECOND;
            drawPiece(batch, art, tint, parentAlpha, x + indent, y + 3, 24, height - 6);
            super.draw(batch, parentAlpha);
        }
    }

    // endregion Order of battle

    // region Page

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
        float top = height - TOP;
        placeRail(top);
        float left = MARGIN + RAIL_WIDTH + RAIL_GAP;
        float right = width - MARGIN - PANEL_WIDTH - PANEL_GAP;
        viewer.setBounds(left, MARGIN, Math.max(1, right - left), Math.max(1, top - CRUMBS - MARGIN));
        empty.setWidth(Math.min(360, viewer.getWidth() - 40));
        empty.setHeight(empty.getPrefHeight());
        empty.setPosition(MathUtils.round(viewer.getX() + (viewer.getWidth() - empty.getWidth()) / 2),
              MathUtils.round(viewer.getY() + (viewer.getHeight() - empty.getHeight()) / 2));
        placeCrumbs();
        panel.place();
    }

    /** Shows what changed with the choices: the empty table's words and the buttons that need a force. */
    private void refresh() {
        empty.setVisible(roster == null && idle());
        clear.setDisabled(roster == null);
        rollButton.setTouchable(menu == null ? Touchable.disabled : Touchable.enabled);
    }

    /**
     * Fills {@code boxes} with where the page's text and panels sit, x, y, right and top in stage units, for the map's
     * names to keep out of.
     */
    void keepOut(FloatArray boxes) {
        boxes.clear();
        float pad = 10;
        SetupLayout.keepOut(boxes, heading, subtitle);
        boxes.addAll(MARGIN - pad, MARGIN - pad, getWidth() - MARGIN + pad, getHeight() - TOP + pad);
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        for (Tag tag : tagList) {
            tag.place();
        }
        if (roster == null) {
            empty.setVisible(idle());
        }
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        SetupLayout.shade(paint, batch, parentAlpha * getColor().a, heading);
        float alpha = parentAlpha * getColor().a;
        float x = viewer.getX();
        float y = viewer.getY();
        float width = viewer.getWidth();
        float height = viewer.getHeight();
        for (int i = 0; i < 2; i++) {
            paint.spot(batch, SetupColors.BASE, alpha * 0.9f, x - width * 0.35f, y - height * 0.3f, width * 1.7f,
                  height * 1.5f);
        }
        paint.spot(batch, UiTheme.MINT, alpha * 0.05f, x + width * 0.1f, y + height * 0.05f, width * 0.8f,
              height * 0.7f);
        super.draw(batch, parentAlpha);
    }

    /** Lets the worker go and the table's pictures with it. */
    void dispose() {
        executor.shutdownNow();
        table.dispose();
    }

    // endregion Page
}
