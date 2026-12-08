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

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import com.badlogic.gdx.Gdx;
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
import com.badlogic.gdx.utils.FloatArray;
import jakarta.annotation.Nullable;
import megamek.client.ui.clientGUI.boardview.gpu.GpuMeeplePreview;
import megamek.client.ui.gdx.UiButton;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiTheme;
import megamek.common.icons.AbstractIcon;
import megamek.common.icons.Camouflage;
import megamek.common.units.Entity;
import megamek.logging.MMLogger;
import mekhq.campaign.icons.LayeredFormationIcon;
import mekhq.campaign.icons.StandardFormationIcon;
import mekhq.campaign.universe.Faction;
import mekhq.gui.gdx.hub.CompanyChoices.Swatch;

/**
 * The new-campaign flow's fourth step: the company itself. Under the heading its insignia, its name and a die that rolls
 * one; under it the colours it paints its units in and the insignia it flies, which can be taken from a picture or built
 * of a shape, a field, an emblem and a border; and on the right a 'Mek on a board hex in those colours, drawn as the
 * board draws it, which can be turned. While an insignia is built it stands large in the 'Mek's place.
 */
final class CompanyStep extends Group {
    private static final MMLogger LOGGER = MMLogger.create(CompanyStep.class);

    /** What the page asks of the flow. */
    interface Listener {
        /** The company's name is now {@code name}. */
        void named(String name);

        /** Asks the player for a picture to fly as the insignia; {@code chosen} gets it, or null when they cancel. */
        void choosePicture(Consumer<File> chosen);
    }

    private static final float MARGIN = 40;
    /** The name row: how far below the heading it starts, how tall it is, and its insignia's and field's widths. */
    private static final float ROW_GAP = 24;
    private static final float ROW_HEIGHT = 64;
    private static final float BADGE_WIDTH = 104;
    private static final float FIELD_WIDTH = 460;
    private static final float ROW_SPACE = 12;
    /** How much larger than the heading font the name is drawn, at most. */
    private static final float FIELD_SCALE = 1.5f;
    private static final float WORLD_RING = 30;
    private static final int NAME_LENGTH = 32;
    /** The room between the name and the locker under it, and between them and the 'Mek beside them. */
    private static final float COLUMN_GAP = 20;
    private static final float VIEWER_GAP = 40;
    /** How far the locker's contents are inset, and the room between its sections. */
    private static final float LOCKER_PAD = 16;
    private static final float SECTION_GAP = 20;
    /** How many colours the locker shows in a row, which the arrow keys step a row by. */
    static final int COLOUR_COLUMNS = 8;
    private static final int BADGE_COLUMNS = 5;
    /** How much wider than tall an insignia's cell is. */
    private static final float INSIGNIA_ASPECT = 1.6f;
    /** How many choices the builder shows in a row. */
    private static final int BUILD_COLUMNS = 6;
    private static final float CELL = 58;
    private static final float CELL_GAP = 7;
    private static final float CHIP_HEIGHT = 28;
    private static final float BUTTON_HEIGHT = 34;
    private static final float TAB_HEIGHT = 28;
    private static final float TAB_SPACE = 22;
    /** How many pixels across the pictures are read at, and the insignia being built is painted at. */
    private static final int THUMB = 128;
    private static final int SHOWN = 512;
    /** How many painted insignia are kept to draw before those least lately drawn are let go. */
    private static final int PAINTED_KEPT = 240;
    /** The insignia being built: its greatest size, and the room between it and the die under it. */
    private static final float SHOWCASE_SIZE = 400;
    private static final float SHOWCASE_GAP = 36;
    private static final float MONOGRAM_WIDTH = 160;
    private static final float MONOGRAM_HEIGHT = 36;
    /** How many pictures are read together. */
    private static final int BATCH = 10;
    /** How far the 'Mek starts turned, how far a drag turns it per stage unit, and how fast a spin dies away. */
    private static final float START_TURN = 0;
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

    /** The parts of an insignia, a tab each while it is built. */
    private enum Part {
        SHAPE, FIELD, EMBLEM, BORDER;

        String title() {
            return getText("NewCampaign.company.part." + name().toLowerCase(Locale.ROOT));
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
    private final NameRow nameRow;
    private final Locker locker;
    private final Viewer viewer;
    private final Showcase showcase;
    /** The world chosen, ringed on the map beside the 'Mek, and where it shows; NaN while it does not. */
    private final Label worldName;
    private float worldX = Float.NaN;
    private float worldY = Float.NaN;
    /** Each picture read so far, by its key, and the keys asked for, read or not. */
    private final Map<String, Texture> pictures = new HashMap<>();
    private final Set<String> asked = new HashSet<>();
    private final Map<Tab, List<Swatch>> swatches = new HashMap<>();
    /** The insignia offered, the player's own first, and those they made or took from a picture this time. */
    private List<StandardFormationIcon> insignia = List.of();
    private final List<StandardFormationIcon> made = new ArrayList<>();
    private Tab tab = Tab.PATTERNS;
    private @Nullable Swatch colours;
    private @Nullable StandardFormationIcon flown;
    /**
     * The insignia rolled for the company when it was first offered, offered first and flown until the player chooses
     * another; it is saved as a picture only once the campaign is made with it.
     */
    private @Nullable InsigniaDesign rolled;
    private boolean rolledFlown;
    /** Whether the insignia being built started from the rolled one. */
    private boolean buildingRolled;
    private @Nullable Faction faction;
    private int year;
    /** Whether a picture is being asked for or taken in. */
    private boolean importing;
    /** The insignia being built, the part shown, and whether the last one finished is being saved. */
    private boolean building;
    private @Nullable InsigniaDesign design;
    private Part part = Part.SHAPE;
    private boolean saving;
    private final Random dice = new Random();
    /** The insignia built this time, by the picture each was saved as, to build on again. */
    private final Map<StandardFormationIcon, InsigniaDesign> designed = new HashMap<>();
    /** The insignia painted, by key, least lately drawn first; and the keys asked for, painted or not. */
    private final Map<String, Texture> painted = new LinkedHashMap<>(64, 0.75f, true);
    private final Set<String> paintAsked = new HashSet<>();
    /** The worker that paints the 'Mek, the latest painting asked of it, and the last it finished. */
    private final ExecutorService painter = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "Company preview");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicReference<Request> wanted = new AtomicReference<>();
    private final AtomicReference<Ready> readied = new AtomicReference<>();
    /** The painter's own: the 'Meks it has read, by whom and when they are for; null for none in service. */
    private final Map<String, Optional<Entity>> models = new HashMap<>();
    private boolean tokenShown;
    private boolean warmed;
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
        for (Label label : new Label[] { heading, subtitle }) {
            label.setTouchable(Touchable.disabled);
            addActor(label);
        }
        worldName = ui.label("", "hud-name", 13, UiTheme.TEXT);
        worldName.setTouchable(Touchable.disabled);
        viewer = new Viewer();
        addActor(viewer);
        showcase = new Showcase();
        addActor(showcase);
        nameRow = new NameRow();
        addActor(nameRow);
        locker = new Locker();
        addActor(locker);
    }

    /**
     * Offers the company a name, colours and an insignia for a force serving {@code serving} from {@code startYear} on
     * {@code world}. What was chosen before stays chosen where it can.
     */
    void offer(Faction serving, int startYear, String world) {
        prepare(serving, startYear);
        worldName.setText(UiTheme.upper(world));
        worldName.pack();
        if (nameRow.field.getText().isBlank()) {
            roll(false);
        }
        Tab holding = holding(colours);
        show(holding == null ? tab : holding);
    }

    /**
     * Readies the page for a force serving {@code serving} from {@code startYear} before it shows: reads its colours
     * and insignia, and has the 'Mek painted, so the page shows at once when the player comes to it.
     */
    void prepare(Faction serving, int startYear) {
        boolean changed = faction != serving || year != startYear;
        faction = serving;
        year = startYear;
        if (changed) {
            swatches.put(Tab.PATTERNS, CompanyChoices.patterns());
            swatches.put(Tab.SOLIDS, CompanyChoices.solids());
            swatches.put(Tab.FAMOUS, CompanyChoices.famous(serving, startYear));
            offerInsignia();
            locker.offer();
        }
        if (rolled == null && !rolledFlown && flown == null && made.isEmpty()) {
            rolled = InsigniaDesign.random(dice);
            rolledFlown = true;
            paintedPicture(rolled, THUMB);
        }
        if (colours == null) {
            colours = first();
        }
        if (changed) {
            Tab holding = holding(colours);
            show(holding == null ? tab : holding);
            paint();
        }
    }

    /** Offers the insignia the player made first, then those of the force's faction and the units'. */
    private void offerInsignia() {
        List<StandardFormationIcon> offered = new ArrayList<>(made);
        if (faction != null) {
            for (StandardFormationIcon each : CompanyChoices.insignia(faction, year)) {
                if (!offered.contains(each)) {
                    offered.add(each);
                }
            }
        }
        insignia = offered;
        if (flown != null && !insignia.contains(flown)) {
            flown = null;
        }
        locker.insigniaGrid.reveal();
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

    /** Rolls a name for the company, the die turning as it does. */
    void roll() {
        roll(true);
    }

    private void roll(boolean shown) {
        if (faction == null) {
            return;
        }
        String name = CompanyChoices.randomName(faction);
        if (name.length() > NAME_LENGTH) {
            name = name.substring(0, NAME_LENGTH).trim();
        }
        nameRow.name(name);
        if (shown) {
            nameRow.die.roll();
        }
    }

    /** The company's name as typed. */
    String name() {
        return nameRow.field.getText().trim();
    }

    /** The colours chosen, or null when there are none to choose from. */
    @Nullable Camouflage camouflage() {
        return colours == null ? null : colours.camouflage();
    }

    /** The insignia chosen, or null for none; the one rolled is saved among the units' insignia first. */
    @Nullable StandardFormationIcon icon() {
        if (rolledFlown && rolled != null) {
            InsigniaDesign kept = rolled;
            StandardFormationIcon icon = CompanyChoices.save(InsigniaPainter.paint(kept, SHOWN), name());
            if (icon == null) {
                return null;
            }
            designed.put(icon, kept);
            made.remove(icon);
            made.add(0, icon);
            rolled = null;
            offerInsignia();
            fly(icon);
        }
        return flown;
    }

    /** Chooses the colours {@code by} along, a row along for {@link #COLOUR_COLUMNS}; not while building. */
    void move(int by) {
        List<Swatch> shown = swatches.getOrDefault(tab, List.of());
        if (building || shown.isEmpty()) {
            return;
        }
        int at = colours == null ? -1 : shown.indexOf(colours);
        choose(shown.get(at < 0 ? 0 : MathUtils.clamp(at + by, 0, shown.size() - 1)));
    }

    /**
     * Shows the next tab with colours in it, or the one before when {@code by} is negative; the next part while an
     * insignia is being built.
     */
    void cycleTab(int by) {
        if (building) {
            Part[] parts = Part.values();
            part(parts[Math.floorMod(part.ordinal() + Integer.signum(by), parts.length)]);
            return;
        }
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

    /** Whether the name field or the monogram's has the keyboard. */
    boolean typing() {
        Stage stage = getStage();
        return stage != null && (stage.getKeyboardFocus() == nameRow.field
              || stage.getKeyboardFocus() == locker.monogram);
    }

    /** Whether an insignia is being built. */
    boolean building() {
        return building;
    }

    /** Starts building an insignia: the one flown when it was built here, else one rolled. */
    void startBuild() {
        if (building) {
            return;
        }
        buildingRolled = rolledFlown && rolled != null;
        InsigniaDesign before = buildingRolled ? rolled : flown == null ? null : designed.get(flown);
        building = true;
        part = Part.SHAPE;
        design(before == null ? InsigniaDesign.random(dice) : before);
        mode();
    }

    /** Stops building the insignia: saves and flies it when {@code keep}, else leaves it. */
    void build(boolean keep) {
        if (!building || keep && saving) {
            return;
        }
        InsigniaDesign built = design;
        building = false;
        mode();
        if (!keep || built == null) {
            return;
        }
        saving = true;
        boolean fromRolled = buildingRolled;
        String named = name();
        CompletableFuture.supplyAsync(() -> CompanyChoices.save(InsigniaPainter.paint(built, SHOWN), named))
              .whenComplete((icon, failure) -> Gdx.app.postRunnable(() -> {
                  saving = false;
                  if (failure != null) {
                      LOGGER.error("Could not save the insignia", failure);
                  } else if (icon != null) {
                      designed.put(icon, built);
                      made.remove(icon);
                      made.add(0, icon);
                      if (fromRolled) {
                          rolled = null;
                      }
                      offerInsignia();
                      fly(icon);
                  }
                  locker.refresh();
              }));
    }

    /** Rolls a new insignia to build on, the die under it turning as it does. */
    void rollInsignia() {
        if (building) {
            design(InsigniaDesign.random(dice));
            showcase.die.roll();
        }
    }

    /** Shows what is chosen from now, or what an insignia is built of, and the 'Mek or the insignia large. */
    private void mode() {
        viewer.setVisible(!building);
        showcase.setVisible(building);
        locker.mode();
    }

    private void part(Part shown) {
        part = shown;
        locker.parts();
    }

    /** Builds on {@code to}, and paints it large. */
    private void design(InsigniaDesign to) {
        design = to;
        locker.monogram(to.monogram());
        paintedPicture(to, SHOWN);
        paintedPicture(to, THUMB);
        locker.refresh();
    }

    /** Asks the player for a picture, and flies it once it is among the units' insignia. */
    private void fromFile() {
        if (importing || building) {
            return;
        }
        importing = true;
        locker.refresh();
        listener.choosePicture(file -> {
            if (file == null) {
                importing = false;
                locker.refresh();
                return;
            }
            CompletableFuture.supplyAsync(() -> CompanyChoices.adopt(file))
                  .whenComplete((icon, failure) -> Gdx.app.postRunnable(() -> {
                      importing = false;
                      if (failure != null) {
                          LOGGER.error("Could not take the picture as an insignia", failure);
                      } else if (icon != null) {
                          made.remove(icon);
                          made.add(0, icon);
                          offerInsignia();
                          fly(icon);
                      }
                      locker.refresh();
                  }));
        });
    }

    /** Flies the insignia offered at {@code index}, for the snapshots. */
    void flyOffered(int index) {
        if (index < insignia.size()) {
            fly(insignia.get(index));
        }
    }

    private void fly(@Nullable StandardFormationIcon chosen) {
        flown = chosen;
        rolledFlown = false;
        if (chosen != null) {
            read(List.of(chosen), THUMB, false);
        }
        locker.insigniaGrid.reveal();
    }

    private void choose(Swatch swatch) {
        colours = swatch;
        locker.colourGrid.reveal();
        paint();
    }

    private void show(Tab shown) {
        tab = shown;
        locker.colourGrid.reveal();
    }

    /** Whether the page's pictures are read and the 'Mek is drawn in the colours chosen. */
    boolean ready() {
        return images.idle() && tokenShown && wanted.get() == null && readied.get() == null && drawn != null;
    }

    // region Pictures

    private static String key(AbstractIcon icon, int size) {
        String kind = icon instanceof Camouflage ? "camo" : icon instanceof LayeredFormationIcon ? "layered" : "icon";
        String name = icon instanceof Camouflage ? icon.getCategory() + '/' + icon.getFilename() : icon.toString();
        return kind + ':' + size + ':' + name;
    }

    private @Nullable Texture picture(@Nullable AbstractIcon icon, int size) {
        return icon == null ? null : pictures.get(key(icon, size));
    }

    /**
     * Reads the pictures of {@code icons} not yet asked for, a few at a time, {@code size} texels across: cut to fill
     * it when {@code cover}, else whole within it.
     */
    private void read(List<? extends AbstractIcon> icons, int size, boolean cover) {
        List<AbstractIcon> unread = new ArrayList<>();
        for (AbstractIcon icon : icons) {
            if (asked.add(key(icon, size))) {
                unread.add(icon);
            }
        }
        for (int from = 0; from < unread.size(); from += BATCH) {
            List<Supplier<java.awt.Image>> reads = new ArrayList<>();
            List<Consumer<Texture>> loaded = new ArrayList<>();
            for (AbstractIcon icon : unread.subList(from, Math.min(unread.size(), from + BATCH))) {
                reads.add(icon::getBaseImage);
                String key = key(icon, size);
                loaded.add(texture -> pictures.put(key, texture));
            }
            images.load(SetupImages.drawn(reads, size, size, cover), true, loaded);
        }
    }

    /**
     * The insignia {@code shown} painted {@code size} texels across, or null until it is; asks for it to be painted
     * the first time. Those least lately drawn are let go once there are many.
     */
    private @Nullable Texture paintedPicture(InsigniaDesign shown, int size) {
        String key = size + ":" + shown;
        Texture texture = painted.get(key);
        if (texture == null && paintAsked.add(key)) {
            images.load(SetupImages.drawn(List.of(() -> InsigniaPainter.paint(shown, size)), size, size, false),
                  true, List.of(loaded -> {
                      painted.put(key, loaded);
                      forget();
                  }));
        }
        return texture;
    }

    /** Lets go of the insignia least lately drawn, past {@link #PAINTED_KEPT}, but for those still shown. */
    private void forget() {
        Iterator<Map.Entry<String, Texture>> entries = painted.entrySet().iterator();
        while (painted.size() > PAINTED_KEPT && entries.hasNext()) {
            Map.Entry<String, Texture> entry = entries.next();
            Texture texture = entry.getValue();
            if (showcase.held.last != texture && nameRow.badge.held.last != texture) {
                entries.remove();
                paintAsked.remove(entry.getKey());
                images.release(texture);
            }
        }
    }

    /** Draws {@code texture} as large as fits in the box, about its middle, keeping its shape. */
    private void fitted(Batch batch, Texture texture, float alpha, float x, float y, float width, float height) {
        float scale = Math.min(width / texture.getWidth(), height / texture.getHeight());
        float shownWidth = texture.getWidth() * scale;
        float shownHeight = texture.getHeight() * scale;
        paint.image(batch, texture, Color.WHITE, alpha, MathUtils.round(x + (width - shownWidth) / 2),
              MathUtils.round(y + (height - shownHeight) / 2), shownWidth, shownHeight);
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
            Entity model = models.computeIfAbsent(request.clan() + "/" + request.year(),
                  key -> Optional.ofNullable(CompanyChoices.preview(request.clan(), request.year()))).orElse(null);
            if (model == null) {
                readied.set(new Ready(null));
                return;
            }
            model.setCamouflage(request.camouflage());
            readied.set(new Ready(GpuMeeplePreview.prepare(model)));
        } catch (RuntimeException ex) {
            LOGGER.error("Could not paint the company's 'Mek", ex);
            readied.set(new Ready(null));
        }
    }

    /**
     * Draws the 'Mek in the colours chosen, at {@code scale} pixels to the stage unit; on the GPU thread before the
     * stage is drawn, while it does not draw to the screen.
     */
    void renderPreview(float scale) {
        Ready ready = readied.getAndSet(null);
        if (ready != null) {
            preview.show(ready.token());
            tokenShown = true;
            warmed = false;
        }
        // Hidden, the 'Mek is drawn once all the same, for its programs to link before the page shows
        if (viewer.getWidth() <= 0 || viewer.getHeight() <= 0 || !isVisible() && (warmed || !tokenShown)) {
            return;
        }
        drawn = preview.render(MathUtils.round(viewer.getWidth() * scale), MathUtils.round(viewer.getHeight() * scale),
              viewer.turn);
        warmed = drawn != null;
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
        // The company down the left, the name over what it wears; the 'Mek wearing it large on the right
        nameRow.place(MARGIN, heading.getY() - ROW_GAP);
        float column = nameRow.getWidth();
        locker.place(MARGIN, MARGIN, column, Math.max(0, nameRow.getY() - COLUMN_GAP - MARGIN));
        float viewerX = MARGIN + column + VIEWER_GAP;
        viewer.setBounds(viewerX, MARGIN, Math.max(0, MathUtils.round(width - MARGIN - viewerX)),
              Math.max(0, MathUtils.round(heading.getTop() - MARGIN)));
        showcase.place(viewer.getX(), viewer.getY(), viewer.getWidth(), viewer.getHeight());
    }

    /**
     * Fills {@code boxes} with where the page's text and panels sit, x, y, right and top in stage units, for the map's
     * names to keep out of.
     */
    void keepOut(FloatArray boxes) {
        boxes.clear();
        float pad = 10;
        SetupLayout.keepOut(boxes, heading, subtitle);
        boxes.addAll(nameRow.getX() - pad, nameRow.getY() - pad, nameRow.getRight() + pad, nameRow.getTop() + pad);
        boxes.addAll(locker.getX() - pad, locker.getY() + locker.bottom() - pad, locker.getRight() + pad,
              locker.getTop() + pad);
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
        SetupLayout.shade(paint, batch, alpha, heading);
        float labelRight = worldX + WORLD_RING / 2 + 10 + worldName.getWidth();
        if (!building && !Float.isNaN(worldX) && worldX - WORLD_RING > locker.getRight() + 10
              && labelRight < getWidth() - 10) {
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

    private Label caption(String text) {
        Label caption = ui.label(UiTheme.upper(text), "hud-caption", 10.5f, SetupColors.MUTED);
        caption.setTouchable(Touchable.disabled);
        return caption;
    }

    /** Has Esc and Enter in {@code field} let go of the keyboard, rather than leave the page or go on. */
    private static void letGoOnEscape(TextField field) {
        field.addCaptureListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode != Input.Keys.ESCAPE && keycode != Input.Keys.ENTER
                      && keycode != Input.Keys.NUMPAD_ENTER) {
                    return false;
                }
                Stage stage = event.getStage();
                if (stage != null) {
                    stage.setKeyboardFocus(null);
                }
                event.stop();
                return true;
            }
        });
    }

    /** The company's insignia, its name, and the die that rolls one. */
    private final class NameRow extends Group {
        private final Badge badge;
        private final TextField field;
        private final Group fieldBox;
        private final GlyphLayout measure = new GlyphLayout();
        private final Die die;
        private float focus;

        NameRow() {
            setTransform(false);
            setTouchable(Touchable.childrenOnly);
            badge = new Badge();
            addActor(badge);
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
                listener.named(CompanyStep.this.name());
                fit();
            });
            letGoOnEscape(field);
            fieldBox = new Group();
            fieldBox.setTransform(true);
            fieldBox.setScale(FIELD_SCALE);
            fieldBox.addActor(field);
            addActor(fieldBox);
            die = new Die(CompanyStep.this::roll);
            addActor(die);
        }

        void name(String name) {
            field.setText(name);
            field.setCursorPosition(name.length());
            listener.named(CompanyStep.this.name());
            fit();
        }

        /** Lays the row out from its top left at ({@code x}, {@code top}). */
        void place(float x, float top) {
            float fieldX = BADGE_WIDTH + ROW_SPACE;
            setBounds(MathUtils.round(x), MathUtils.round(top - ROW_HEIGHT),
                  fieldX + FIELD_WIDTH + ROW_SPACE + ROW_HEIGHT, ROW_HEIGHT);
            badge.setBounds(0, 0, BADGE_WIDTH, ROW_HEIGHT);
            die.setBounds(fieldX + FIELD_WIDTH + ROW_SPACE, 0, ROW_HEIGHT, ROW_HEIGHT);
            fit();
        }

        /** Sizes the name down from its full size as far as it must to show whole in the field. */
        private void fit() {
            float room = FIELD_WIDTH - 2 * 16;
            measure.setText(field.getStyle().font, field.getText());
            float scale = MathUtils.clamp(room / (measure.width + 8), 1, FIELD_SCALE);
            float textHeight = field.getPrefHeight();
            field.setSize(room / scale, textHeight);
            fieldBox.setScale(scale);
            fieldBox.setSize(field.getWidth(), textHeight);
            fieldBox.setPosition(BADGE_WIDTH + ROW_SPACE + 16,
                  MathUtils.round((ROW_HEIGHT - textHeight * scale) / 2));
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            focus = SetupColors.ease(focus, typing() ? 1 : 0, delta);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float fieldX = getX() + BADGE_WIDTH + ROW_SPACE;
            float y = getY();
            paint.rect(batch, SetupColors.PLATE, parentAlpha, fieldX, y, FIELD_WIDTH, ROW_HEIGHT);
            paint.frame(batch, SetupColors.mix(SetupColors.CONTROL, UiTheme.MINT, focus), parentAlpha, fieldX, y,
                  FIELD_WIDTH, ROW_HEIGHT, 1);
            if (focus > 0.01f) {
                paint.rect(batch, UiTheme.MINT, parentAlpha * focus, fieldX, y, FIELD_WIDTH, 2);
            }
            super.draw(batch, parentAlpha);
        }
    }

    /** The insignia flown, or the one being built, or its empty place. */
    private final class Badge extends Actor {
        private final Held held = new Held();

        Badge() {
            setTouchable(Touchable.disabled);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            InsigniaDesign drawn = building ? design : rolledFlown ? rolled : null;
            if (drawn == null && flown == null) {
                paint.ticks(batch, SetupColors.SUBTLE, parentAlpha, x, y, width, height, 10, 1);
                return;
            }
            paint.rect(batch, SetupColors.PLATE, parentAlpha, x, y, width, height);
            paint.frame(batch, SetupColors.SUBTLE, parentAlpha, x, y, width, height, 1);
            Texture texture = drawn != null ? held.hold(paintedPicture(drawn, THUMB)) : picture(flown, THUMB);
            if (texture != null) {
                fitted(batch, texture, parentAlpha, x + 6, y + 6, width - 12, height - 12);
            }
        }
    }

    /** A die, showing six until it is first rolled: a click rolls, and its face turns as it does. */
    private final class Die extends Actor {
        private final ClickListener click;
        private float hover;
        private float rolling;
        private int face = 6;

        Die(Runnable rolled) {
            setTouchable(Touchable.enabled);
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    rolled.run();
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
            float body = 28;
            float left = x + (size - body) / 2;
            float bottom = y + (size - body) / 2;
            Color line = SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, hover);
            paint.frame(batch, line, parentAlpha, MathUtils.round(left), MathUtils.round(bottom), body, body, 1.5f);
            float middleX = left + body / 2;
            float middleY = bottom + body / 2;
            float step = 7.5f;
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

    /**
     * The colours and insignia to choose from: tabs of colours over a grid of them, and the insignia under them; or,
     * while one is being built, a tab for each of its parts with the choices and colours of that part.
     */
    private final class Locker extends Group {
        private final Label coloursCaption;
        private final TabRow colourTabs;
        private final Grid colourGrid;
        private final Label insigniaCaption;
        private final UiButton fromFile;
        private final UiButton builder;
        private final Grid insigniaGrid;
        private final List<Actor> picking;
        private final Label buildCaption;
        private final TabRow partTabs;
        private final Map<Part, Grid> partGrids = new HashMap<>();
        /** Under each part's choices, its colours: a caption over a row of swatches each. */
        private final Map<Part, List<Label>> swatchCaptions = new HashMap<>();
        private final Map<Part, List<Grid>> swatchGrids = new HashMap<>();
        private final Label monogramCaption;
        private final TextField monogram;
        private final UiButton cancel;
        private final UiButton done;
        private final List<Actor> building;
        private float monogramFocus;

        Locker() {
            setTransform(false);
            setTouchable(Touchable.enabled);
            coloursCaption = caption(getText("NewCampaign.company.colours"));
            List<String> tabTitles = new ArrayList<>();
            for (Tab each : Tab.values()) {
                tabTitles.add(each.title());
            }
            colourTabs = new TabRow(tabTitles, () -> tab.ordinal(), index -> show(Tab.values()[index]),
                  index -> !swatches.getOrDefault(Tab.values()[index], List.of()).isEmpty());
            colourGrid = new Grid(colourCells(), COLOUR_COLUMNS, 1, true);
            insigniaCaption = caption(getText("NewCampaign.company.insignia"));
            fromFile = chip(getText("NewCampaign.company.fromFile"), "button-secondary", "folder");
            UiKit.onChange(fromFile, CompanyStep.this::fromFile);
            builder = chip(getText("NewCampaign.company.build"), "button-secondary", "edit");
            UiKit.onChange(builder, CompanyStep.this::startBuild);
            insigniaGrid = new Grid(insigniaCells(), BADGE_COLUMNS, INSIGNIA_ASPECT, false);
            picking = List.of(coloursCaption, colourTabs, colourGrid, insigniaCaption, fromFile, builder,
                  insigniaGrid);

            buildCaption = caption(getText("NewCampaign.company.insignia"));
            List<String> partTitles = new ArrayList<>();
            for (Part each : Part.values()) {
                partTitles.add(each.title());
            }
            partTabs = new TabRow(partTitles, () -> part.ordinal(), index -> part(Part.values()[index]),
                  index -> true);
            List<String> emblems = InsigniaDesign.emblems();
            InsigniaDesign.Shape[] shapes = InsigniaDesign.Shape.values();
            InsigniaDesign.Division[] divisions = InsigniaDesign.Division.values();
            InsigniaDesign.Border[] borders = InsigniaDesign.Border.values();
            partGrids.put(Part.SHAPE, new Grid(designCells(shapes.length, index -> built().withShape(shapes[index]),
                  () -> built().shape().ordinal()), BUILD_COLUMNS, 1, false));
            partGrids.put(Part.FIELD, new Grid(designCells(divisions.length,
                  index -> built().withDivision(divisions[index]), () -> built().division().ordinal()),
                  BUILD_COLUMNS, 1, false));
            partGrids.put(Part.EMBLEM, new Grid(designCells(emblems.size() + 1,
                  index -> built().withEmblem(index == 0 ? null : emblems.get(index - 1)), () -> {
                      InsigniaDesign shown = built();
                      return shown.lettered() ? -1 : shown.emblem() == null ? 0 : emblems.indexOf(shown.emblem()) + 1;
                  }), BUILD_COLUMNS, 1, false));
            partGrids.put(Part.BORDER, new Grid(designCells(borders.length, index -> built().withBorder(borders[index]),
                  () -> built().border().ordinal()), BUILD_COLUMNS, 1, false));
            swatches(Part.FIELD, "first", () -> built().field(), index -> design(built().withField(index)));
            swatches(Part.FIELD, "second", () -> built().second(), index -> design(built().withSecond(index)));
            swatches(Part.EMBLEM, "emblem", () -> built().emblemColour(),
                  index -> design(built().withEmblemColour(index)));
            swatches(Part.BORDER, "border", () -> built().borderColour(),
                  index -> design(built().withBorderColour(index)));
            monogramCaption = caption(getText("NewCampaign.company.monogram"));
            TextField.TextFieldStyle style = new TextField.TextFieldStyle(ui.skin.get("hud",
                  TextField.TextFieldStyle.class));
            style.font = ui.skin.getFont("hud-name");
            style.fontColor = UiTheme.TEXT;
            style.background = null;
            style.focusedBackground = null;
            style.cursor = ui.skin.newDrawable("white", UiTheme.MINT);
            monogram = new TextField("", style);
            monogram.setMaxLength(InsigniaDesign.MONOGRAM_LENGTH);
            monogram.setTextFieldFilter((typed, character) -> Character.isLetterOrDigit(character));
            UiKit.onChange(monogram, () -> {
                String typed = monogram.getText().toUpperCase(Locale.ROOT);
                if (!typed.equals(monogram.getText())) {
                    int cursor = monogram.getCursorPosition();
                    monogram.setText(typed);
                    monogram.setCursorPosition(cursor);
                }
                if (design != null && !typed.equals(design.monogram())) {
                    design(design.withMonogram(typed));
                }
            });
            letGoOnEscape(monogram);
            cancel = chip(getText("NewCampaign.company.cancel"), "button-quiet", null);
            UiKit.onChange(cancel, () -> build(false));
            done = chip(getText("NewCampaign.company.done"), "button-primary", null);
            UiKit.onChange(done, () -> build(true));
            List<Actor> all = new ArrayList<>(List.of(buildCaption, partTabs, monogramCaption, monogram, cancel,
                  done));
            all.addAll(partGrids.values());
            swatchCaptions.values().forEach(all::addAll);
            swatchGrids.values().forEach(all::addAll);
            building = all;

            for (Actor actor : picking) {
                addActor(actor);
            }
            for (Actor actor : building) {
                addActor(actor);
            }
            mode();
            // Clicks on the locker are the locker's, not the map's under it
            addListener(new ClickListener());
        }

        /** The insignia being built; there is one whenever its choices are shown. */
        private InsigniaDesign built() {
            return design == null ? InsigniaDesign.random(dice) : design;
        }

        /** Adds a row of the palette's colours under {@code owner}'s choices, captioned {@code key}. */
        private void swatches(Part owner, String key, IntSupplier chosen, IntConsumer choose) {
            swatchCaptions.computeIfAbsent(owner, each -> new ArrayList<>())
                  .add(caption(getText("NewCampaign.company.colour." + key)));
            swatchGrids.computeIfAbsent(owner, each -> new ArrayList<>())
                  .add(new Grid(swatchCells(chosen, choose), InsigniaDesign.PALETTE.size(), 1, true));
        }

        /** Shows the monogram {@code text}, unless it is being typed. */
        void monogram(String text) {
            if (!monogram.getText().equals(text)) {
                monogram.setText(text);
                monogram.setCursorPosition(text.length());
            }
        }

        private UiButton chip(String text, String style, @Nullable String icon) {
            UiButton button = ui.button(style + UiTheme.COMPACT, icon, ui.cased("button", text), null);
            UiKit.size(button.getLabel(), UiTheme.CAPS_FONT, 12);
            return button;
        }

        /** Shows what is chosen from now, or what an insignia is built of. */
        void mode() {
            for (Actor actor : picking) {
                actor.setVisible(!CompanyStep.this.building);
            }
            for (Actor actor : building) {
                actor.setVisible(CompanyStep.this.building);
            }
            Stage stage = getStage();
            if (!CompanyStep.this.building && stage != null && stage.getKeyboardFocus() == monogram) {
                stage.setKeyboardFocus(null);
            }
            refresh();
            parts();
        }

        /** Shows the choices of the part shown, and lays them out. */
        void parts() {
            if (CompanyStep.this.building) {
                for (Part each : Part.values()) {
                    boolean shown = each == part;
                    partGrids.get(each).setVisible(shown);
                    swatchCaptions.getOrDefault(each, List.of()).forEach(label -> label.setVisible(shown));
                    swatchGrids.getOrDefault(each, List.of()).forEach(grid -> grid.setVisible(shown));
                }
                monogramCaption.setVisible(part == Part.EMBLEM);
                monogram.setVisible(part == Part.EMBLEM);
            }
            place(getX(), getY(), getWidth(), getHeight());
        }

        void refresh() {
            fromFile.setDisabled(importing);
            done.setDisabled(saving || design == null);
            partGrids.values().forEach(Grid::reveal);
            swatchGrids.values().forEach(each -> each.forEach(Grid::reveal));
        }

        /** Shows the tabs that hold colours, and the insignia offered. */
        void offer() {
            place(getX(), getY(), getWidth(), getHeight());
        }

        void place(float x, float y, float width, float height) {
            setBounds(MathUtils.round(x), MathUtils.round(y), width, height);
            if (width <= 0 || height <= 0) {
                return;
            }
            float inner = width - 2 * LOCKER_PAD;
            float captionY = MathUtils.round(height - LOCKER_PAD - coloursCaption.getPrefHeight());

            coloursCaption.pack();
            coloursCaption.setPosition(LOCKER_PAD, captionY);
            colourTabs.place(LOCKER_PAD, captionY - 10, inner);
            // Top down: the colours over the insignia, each in whole rows, half the room each
            float coloursTop = colourTabs.getY() - 14;
            float room = coloursTop - LOCKER_PAD - SECTION_GAP - CHIP_HEIGHT - 12;
            colourGrid.measure(inner, 1);
            insigniaGrid.measure(inner, 1);
            float coloursHeight = colourGrid.whole(room / 2);
            colourGrid.place(LOCKER_PAD, coloursTop - coloursHeight, inner, coloursHeight);
            float chipY = colourGrid.getY() - SECTION_GAP - CHIP_HEIGHT;
            chipRow(chipY, inner, fromFile, builder);
            insigniaCaption.pack();
            insigniaCaption.setPosition(LOCKER_PAD,
                  MathUtils.round(chipY + (CHIP_HEIGHT - insigniaCaption.getHeight()) / 2));
            float insigniaTop = chipY - 12;
            float insigniaHeight = insigniaGrid.whole(insigniaTop - LOCKER_PAD);
            insigniaGrid.place(LOCKER_PAD, insigniaTop - insigniaHeight, inner, insigniaHeight);

            buildCaption.pack();
            buildCaption.setPosition(LOCKER_PAD, captionY);
            partTabs.place(LOCKER_PAD, captionY - 10, inner);
            float half = (inner - 8) / 2;
            cancel.setBounds(LOCKER_PAD, LOCKER_PAD, half, BUTTON_HEIGHT);
            done.setBounds(LOCKER_PAD + half + 8, LOCKER_PAD, half, BUTTON_HEIGHT);
            // Top down under the tabs: the part's choices in whole rows, then its colours, the buttons at the foot
            float choicesTop = partTabs.getY() - 14;
            float foot = LOCKER_PAD + BUTTON_HEIGHT + SECTION_GAP;
            for (Part each : Part.values()) {
                List<Label> captions = swatchCaptions.getOrDefault(each, List.of());
                List<Grid> rows = swatchGrids.getOrDefault(each, List.of());
                float under = 0;
                for (Grid row : rows) {
                    under += SECTION_GAP + captions.get(0).getPrefHeight() + 8 + row.measure(inner, 1);
                }
                if (each == Part.EMBLEM) {
                    under += SECTION_GAP + monogramCaption.getPrefHeight() + 8 + MONOGRAM_HEIGHT;
                }
                Grid choices = partGrids.get(each);
                choices.measure(inner, 1);
                float choicesHeight = Math.min(choices.all(), choices.whole(choicesTop - foot - under));
                choices.place(LOCKER_PAD, choicesTop - choicesHeight, inner, choicesHeight);
                float at = choices.getY();
                for (int i = 0; i < rows.size(); i++) {
                    Label label = captions.get(i);
                    label.pack();
                    at -= SECTION_GAP + label.getHeight();
                    label.setPosition(LOCKER_PAD, MathUtils.round(at));
                    Grid row = rows.get(i);
                    float rowHeight = row.measure(inner, 1);
                    at -= 8 + rowHeight;
                    row.place(LOCKER_PAD, at, inner, rowHeight);
                }
                if (each == Part.EMBLEM) {
                    monogramCaption.pack();
                    at -= SECTION_GAP + monogramCaption.getHeight();
                    monogramCaption.setPosition(LOCKER_PAD, MathUtils.round(at));
                    at -= 8 + MONOGRAM_HEIGHT;
                    float textHeight = monogram.getPrefHeight();
                    monogram.setBounds(LOCKER_PAD + 12, MathUtils.round(at + (MONOGRAM_HEIGHT - textHeight) / 2),
                          MONOGRAM_WIDTH - 24, textHeight);
                }
            }
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            Stage stage = getStage();
            monogramFocus = SetupColors.ease(monogramFocus,
                  stage != null && stage.getKeyboardFocus() == monogram ? 1 : 0, delta);
        }

        /** Sets {@code buttons} in a row at {@code y}, the last at the right edge. */
        private void chipRow(float y, float inner, UiButton... buttons) {
            float right = LOCKER_PAD + inner;
            for (int i = buttons.length - 1; i >= 0; i--) {
                UiButton button = buttons[i];
                float width = Math.max(button.getPrefWidth(), 72);
                button.setBounds(MathUtils.round(right - width), MathUtils.round(y), width, CHIP_HEIGHT);
                right -= width + 8;
            }
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float bottom = bottom();
            paint.rect(batch, SetupColors.PANEL, parentAlpha, x, y + bottom, getWidth(), getHeight() - bottom);
            paint.frame(batch, SetupColors.SUBTLE, parentAlpha, x, y + bottom, getWidth(), getHeight() - bottom, 1);
            if (monogram.isVisible()) {
                float boxX = x + LOCKER_PAD;
                float boxY = y + monogram.getY() - (MONOGRAM_HEIGHT - monogram.getHeight()) / 2;
                paint.rect(batch, SetupColors.PLATE, parentAlpha, boxX, boxY, MONOGRAM_WIDTH, MONOGRAM_HEIGHT);
                paint.frame(batch, SetupColors.mix(SetupColors.CONTROL, UiTheme.MINT, monogramFocus), parentAlpha,
                      boxX, boxY, MONOGRAM_WIDTH, MONOGRAM_HEIGHT, 1);
            }
            super.draw(batch, parentAlpha);
        }

        /** How far above its bottom the panel ends: under the last whole row of insignia, while they are chosen. */
        float bottom() {
            return CompanyStep.this.building ? 0 : Math.max(0, insigniaGrid.getY() - LOCKER_PAD);
        }
    }

    private Cells colourCells() {
        return new Cells() {
            private List<Swatch> shown() {
                return swatches.getOrDefault(tab, List.of());
            }

            @Override
            public int count() {
                return shown().size();
            }

            @Override
            public @Nullable Texture picture(int index) {
                return CompanyStep.this.picture(shown().get(index).camouflage(), THUMB);
            }

            @Override
            public boolean none(int index) {
                return false;
            }

            @Override
            public int chosen() {
                return colours == null ? -1 : shown().indexOf(colours);
            }

            @Override
            public void choose(int index) {
                CompanyStep.this.choose(shown().get(index));
            }

            @Override
            public void read(int from, int to) {
                List<Camouflage> camouflages = new ArrayList<>();
                for (Swatch swatch : shown().subList(from, to)) {
                    camouflages.add(swatch.camouflage());
                }
                CompanyStep.this.read(camouflages, THUMB, true);
            }
        };
    }

    private Cells insigniaCells() {
        return new Cells() {
            /** Where the insignia offered start: after none, and the rolled one while there is one. */
            private int first() {
                return rolled == null ? 1 : 2;
            }

            private boolean isRolled(int index) {
                return rolled != null && index == 1;
            }

            @Override
            public int count() {
                return insignia.size() + first();
            }

            @Override
            public @Nullable Texture picture(int index) {
                if (isRolled(index)) {
                    return paintedPicture(rolled, THUMB);
                }
                return index == 0 ? null : CompanyStep.this.picture(insignia.get(index - first()), THUMB);
            }

            @Override
            public boolean none(int index) {
                return index == 0;
            }

            @Override
            public int chosen() {
                if (rolledFlown && rolled != null) {
                    return 1;
                }
                return flown == null ? 0 : insignia.indexOf(flown) + first();
            }

            @Override
            public void choose(int index) {
                if (isRolled(index)) {
                    fly(null);
                    rolledFlown = true;
                } else {
                    fly(index == 0 ? null : insignia.get(index - first()));
                }
            }

            @Override
            public void read(int from, int to) {
                CompanyStep.this.read(insignia.subList(Math.max(0, from - first()), Math.max(0, to - first())), THUMB,
                      false);
            }
        };
    }

    /**
     * The insignia being built with each of {@code count} choices made, {@code variant} of each, and which is made:
     * a choice's last painting stays until its next is, so a change does not blink.
     */
    private Cells designCells(int count, IntFunction<InsigniaDesign> variant, IntSupplier chosen) {
        return new Cells() {
            private final Held[] held = new Held[count];

            @Override
            public int count() {
                return count;
            }

            @Override
            public @Nullable Texture picture(int index) {
                if (held[index] == null) {
                    held[index] = new Held();
                }
                return held[index].hold(design == null ? null : paintedPicture(variant.apply(index), THUMB));
            }

            @Override
            public int chosen() {
                return design == null ? -1 : chosen.getAsInt();
            }

            @Override
            public void choose(int index) {
                design(variant.apply(index));
            }

            @Override
            public void read(int from, int to) {
                for (int index = from; index < to && design != null; index++) {
                    paintedPicture(variant.apply(index), THUMB);
                }
            }
        };
    }

    /** The palette's colours, {@code chosen} the one chosen and {@code choose} choosing one. */
    private Cells swatchCells(IntSupplier chosen, IntConsumer choose) {
        List<Color> colours = new ArrayList<>();
        for (InsigniaDesign.Hue hue : InsigniaDesign.PALETTE) {
            colours.add(new Color(hue.rgb() << 8 | 0xFF));
        }
        return new Cells() {
            @Override
            public int count() {
                return colours.size();
            }

            @Override
            public @Nullable Texture picture(int index) {
                return null;
            }

            @Override
            public @Nullable Color colour(int index) {
                return colours.get(index);
            }

            @Override
            public int chosen() {
                return design == null ? -1 : chosen.getAsInt();
            }

            @Override
            public void choose(int index) {
                choose.accept(index);
            }
        };
    }

    /** The last picture a place showed, kept until the next is ready. */
    private static final class Held {
        private @Nullable Texture last;

        @Nullable Texture hold(@Nullable Texture now) {
            if (now != null) {
                last = now;
            }
            return last;
        }
    }

    /** What a grid shows: its cells' pictures, which is chosen, and how to choose one and read their pictures. */
    private interface Cells {
        int count();

        @Nullable Texture picture(int index);

        /** The flat colour the cell at {@code index} is, or null when it shows a picture. */
        default @Nullable Color colour(int index) {
            return null;
        }

        /** Whether the cell at {@code index} stands for none. */
        default boolean none(int index) {
            return false;
        }

        /** The index chosen, or -1 for none. */
        int chosen();

        void choose(int index);

        /** Reads the pictures of the cells from {@code from} to before {@code to}. */
        default void read(int from, int to) {
        }
    }

    /** A row of tabs over a line, the one shown bright and underlined. */
    private final class TabRow extends Group {
        private final List<TabButton> buttons = new ArrayList<>();
        private final IntSupplier active;
        private final IntPredicate shown;
        private float underlineX;
        private float underlineWidth;
        private boolean underlinePlaced;

        TabRow(List<String> titles, IntSupplier active, IntConsumer pick, IntPredicate shown) {
            this.active = active;
            this.shown = shown;
            setTransform(false);
            setTouchable(Touchable.childrenOnly);
            for (int i = 0; i < titles.size(); i++) {
                TabButton button = new TabButton(i, titles.get(i), pick);
                buttons.add(button);
                addActor(button);
            }
        }

        /** Lays the row out from its top left at ({@code x}, {@code top}), {@code width} wide. */
        void place(float x, float top, float width) {
            setBounds(MathUtils.round(x), MathUtils.round(top - TAB_HEIGHT), width, TAB_HEIGHT);
            float at = 0;
            for (int i = 0; i < buttons.size(); i++) {
                TabButton button = buttons.get(i);
                button.setVisible(shown.test(i));
                if (button.isVisible()) {
                    button.place(at);
                    at += button.getWidth() + TAB_SPACE;
                }
            }
            TabButton lit = buttons.get(active.getAsInt());
            if (!underlinePlaced && lit.getWidth() > 0) {
                underlineX = lit.getX();
                underlineWidth = lit.getWidth();
                underlinePlaced = true;
            }
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            TabButton lit = buttons.get(active.getAsInt());
            underlineX = SetupColors.ease(underlineX, lit.getX(), delta * 0.8f);
            underlineWidth = SetupColors.ease(underlineWidth, lit.getWidth(), delta * 0.8f);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            paint.rect(batch, SetupColors.SUBTLE, parentAlpha, x, y, getWidth(), 1);
            paint.rect(batch, UiTheme.MINT, parentAlpha, x + underlineX, y - 1, underlineWidth, 2);
            super.draw(batch, parentAlpha);
        }

        /** A tab, bright when it is shown. */
        private final class TabButton extends Group {
            private final int index;
            private final Label name;
            private final ClickListener click;
            private float lit;
            private float hover;

            TabButton(int index, String title, IntConsumer pick) {
                this.index = index;
                setTransform(false);
                setTouchable(Touchable.enabled);
                name = ui.label(title, "hud-button", 13, SetupColors.SECOND);
                name.setTouchable(Touchable.disabled);
                addActor(name);
                click = new ClickListener() {
                    @Override
                    public void clicked(InputEvent event, float x, float y) {
                        pick.accept(TabButton.this.index);
                    }
                };
                addListener(click);
            }

            void place(float x) {
                name.pack();
                name.setPosition(0, MathUtils.round(TAB_HEIGHT - 6 - name.getHeight()));
                setBounds(MathUtils.round(x), 0, name.getWidth(), TAB_HEIGHT);
            }

            @Override
            public void act(float delta) {
                super.act(delta);
                lit = SetupColors.ease(lit, active.getAsInt() == index ? 1 : 0, delta);
                hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
                name.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, Math.max(lit, hover)));
            }
        }
    }

    /** Cells of pictures to choose from, a few rows at a time; the wheel scrolls it. */
    private final class Grid extends Actor {
        private final Cells cells;
        private final int columns;
        /** How much wider than tall a cell is. */
        private final float aspect;
        /** Whether a picture is cut to fill its cell, rather than shown whole on a plate. */
        private final boolean cover;
        private final Label none;
        private float cellWidth = CELL;
        private float cellHeight = CELL;
        /** The rows shown whole, and the rows there is room for, a part of one included. */
        private int rows = 1;
        private float fit = 1;
        /** The row at the top, and where the grid has eased to on its way there, in rows. */
        private float top;
        private float scroll;
        private int hovered = -1;

        Grid(Cells cells, int columns, float aspect, boolean cover) {
            this.cells = cells;
            this.columns = columns;
            this.aspect = aspect;
            this.cover = cover;
            none = ui.label(UiTheme.upper(getText("NewCampaign.company.none")), "hud-caption", 10.5f,
                  SetupColors.MUTED);
            none.pack();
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
                    if (index >= 0 && index < Grid.this.cells.count()) {
                        Grid.this.cells.choose(index);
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

        /** Sizes the cells to {@code width}, room kept for the scroll bar, and returns how tall {@code count} rows are. */
        float measure(float width, int count) {
            cellWidth = (float) Math.floor((width - 10 - (columns - 1) * CELL_GAP) / columns);
            cellHeight = MathUtils.round(cellWidth / aspect);
            return count * cellHeight + (count - 1) * CELL_GAP;
        }

        /** The height of every row. */
        float all() {
            int count = Math.max(1, (cells.count() + columns - 1) / columns);
            return count * cellHeight + (count - 1) * CELL_GAP;
        }

        /** Returns the height of as many whole rows as fit in {@code height}, at least one. */
        float whole(float height) {
            int count = Math.max(1, (int) ((height + CELL_GAP) / (cellHeight + CELL_GAP)));
            return count * cellHeight + (count - 1) * CELL_GAP;
        }

        void place(float x, float y, float width, float height) {
            setBounds(MathUtils.round(x), MathUtils.round(y), width, height);
            fit = (height + CELL_GAP) / (cellHeight + CELL_GAP);
            rows = Math.max(1, (int) fit);
            reveal();
        }

        private float lastTop() {
            return Math.max(0, (cells.count() + columns - 1) / columns - fit);
        }

        private void scrollTo(float row) {
            top = MathUtils.clamp(row, 0, lastTop());
            read();
        }

        /** Scrolls to the cell chosen, else keeps its place, and reads what it shows. */
        void reveal() {
            if (getHeight() <= 0) {
                return;
            }
            int index = cells.chosen();
            if (index < 0) {
                scrollTo(top > lastTop() ? 0 : top);
                return;
            }
            int row = index / columns;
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
            int from = Math.max(0, ((int) Math.floor(top) - 1) * columns);
            int to = Math.min(cells.count(), ((int) Math.ceil(top) + rows + 2) * columns);
            if (from < to) {
                cells.read(from, to);
            }
        }

        /** The index of the cell at ({@code x}, {@code y}), or -1 when none is there. */
        private int at(float x, float y) {
            float pitchX = cellWidth + CELL_GAP;
            float pitchY = cellHeight + CELL_GAP;
            if (x < 0 || y < 0 || x >= columns * pitchX || y > getHeight()) {
                return -1;
            }
            int column = (int) (x / pitchX);
            float down = getHeight() - y + scroll * pitchY;
            int row = (int) (down / pitchY);
            if (x - column * pitchX > cellWidth || down - row * pitchY > cellHeight) {
                return -1;
            }
            int index = row * columns + column;
            return index < cells.count() ? index : -1;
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
            int count = cells.count();
            int chosen = cells.chosen();
            float x = getX();
            float y = getY();
            float height = getHeight();
            float pitchX = cellWidth + CELL_GAP;
            float pitchY = cellHeight + CELL_GAP;
            batch.flush();
            // Room for the chosen cell's frame, which stands out of the cell
            if (clipBegin(x - 3, y - 3, columns * pitchX + 3, height + 6)) {
                int first = Math.max(0, (int) Math.floor(scroll) * columns);
                int last = Math.min(count, ((int) Math.ceil(scroll) + rows + 2) * columns);
                for (int index = first; index < last; index++) {
                    int row = index / columns;
                    float cellX = x + (index % columns) * pitchX;
                    float cellY = y + height - cellHeight - (row - scroll) * pitchY;
                    cell(batch, parentAlpha, index, cellX, cellY);
                    if (index == chosen) {
                        paint.frame(batch, SetupColors.BASE, parentAlpha, cellX + 2, cellY + 2, cellWidth - 4,
                              cellHeight - 4, 2);
                        paint.frame(batch, UiTheme.MINT, parentAlpha, cellX - 3, cellY - 3, cellWidth + 6,
                              cellHeight + 6, 2);
                    } else if (index == hovered) {
                        paint.frame(batch, UiTheme.TEXT, parentAlpha * 0.8f, cellX - 2, cellY - 2, cellWidth + 4,
                              cellHeight + 4, 1);
                    } else {
                        paint.frame(batch, SetupColors.SUBTLE, parentAlpha, cellX, cellY, cellWidth, cellHeight, 1);
                    }
                }
                batch.flush();
                clipEnd();
            }
            int allRows = (count + columns - 1) / columns;
            if (allRows > fit) {
                float trackX = x + getWidth() - 3;
                paint.rect(batch, SetupColors.SUBTLE, parentAlpha, trackX, y, 2, height);
                float thumb = Math.max(18, height * fit / allRows);
                float thumbY = y + height - thumb - (height - thumb) * scroll / Math.max(0.01f, allRows - fit);
                paint.rect(batch, SetupColors.SECOND, parentAlpha, trackX, thumbY, 2, thumb);
            }
        }

        private void cell(Batch batch, float alpha, int index, float cellX, float cellY) {
            Color flat = cells.colour(index);
            if (flat != null) {
                paint.rect(batch, flat, alpha, cellX, cellY, cellWidth, cellHeight);
                return;
            }
            Texture texture = cells.picture(index);
            if (cover && texture != null) {
                paint.image(batch, texture, Color.WHITE, alpha, cellX, cellY, cellWidth, cellHeight);
                return;
            }
            paint.rect(batch, SetupColors.PLATE, alpha, cellX, cellY, cellWidth, cellHeight);
            if (cells.none(index)) {
                none.setPosition(MathUtils.round(cellX + (cellWidth - none.getWidth()) / 2),
                      MathUtils.round(cellY + (cellHeight - none.getHeight()) / 2));
                none.draw(batch, alpha);
            } else if (texture != null) {
                fitted(batch, texture, alpha, cellX + 4, cellY + 4, cellWidth - 8, cellHeight - 8);
            }
        }
    }

    /** The insignia being built, large where the 'Mek stands, and a die under it that rolls another. */
    private final class Showcase extends Group {
        private final Die die = new Die(CompanyStep.this::rollInsignia);
        private final Held held = new Held();
        private float size;

        Showcase() {
            setTransform(false);
            setTouchable(Touchable.childrenOnly);
            setVisible(false);
            addActor(die);
        }

        void place(float x, float y, float width, float height) {
            setBounds(x, y, width, height);
            size = MathUtils.round(Math.min(SHOWCASE_SIZE, Math.min(width * 0.7f,
                  height - 2 * (SHOWCASE_GAP + ROW_HEIGHT))));
            float block = size + SHOWCASE_GAP + ROW_HEIGHT;
            die.setBounds(MathUtils.round((width - ROW_HEIGHT) / 2), MathUtils.round((height - block) / 2),
                  ROW_HEIGHT, ROW_HEIGHT);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (design == null || size <= 0) {
                return;
            }
            float width = getWidth();
            float height = getHeight();
            float left = getX() + MathUtils.round((width - size) / 2);
            float bottom = getY() + die.getY() + ROW_HEIGHT + SHOWCASE_GAP;
            // A pool of dark for the insignia to stand in, and its shadow under it
            paint.spot(batch, SetupColors.BASE, parentAlpha * 0.85f, getX() - width * 0.1f, getY() - height * 0.05f,
                  width * 1.2f, height * 1.1f);
            paint.spot(batch, UiTheme.MINT, parentAlpha * 0.06f, left - size * 0.4f, bottom - size * 0.4f,
                  size * 1.8f, size * 1.8f);
            paint.spot(batch, SetupColors.BASE, parentAlpha * 0.8f, left + size * 0.08f, bottom - size * 0.1f,
                  size * 0.84f, size * 0.9f);
            Texture texture = held.hold(paintedPicture(design, SHOWN));
            if (texture != null) {
                paint.image(batch, texture, Color.WHITE, parentAlpha, left, bottom, size, size);
            }
            super.draw(batch, parentAlpha);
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
                    float delta = Math.max(1 / 120f, Gdx.graphics.getDeltaTime());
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
