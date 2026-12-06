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
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.FloatArray;
import jakarta.annotation.Nullable;
import megamek.client.ui.gdx.UiButton;
import megamek.client.ui.gdx.UiKit;
import megamek.client.ui.gdx.UiMenuList;
import megamek.client.ui.gdx.UiTheme;
import mekhq.gui.gdx.hub.HomeWorldChoices.Icon;
import mekhq.gui.gdx.hub.HomeWorldChoices.World;
import mekhq.gui.model.view.StarMap;

/**
 * The new-campaign flow's third step: the world the force starts on. Down the left the worlds suggested for whom it
 * serves, under a search for any other; on the right what the world chosen is like, a line from it to its star; and on
 * the map, which can be moved and zoomed, the suggested worlds ringed and named.
 */
final class HomeWorldStep extends Group {
    /** What the page asks of the flow. */
    interface Listener {
        /** The player picked the system {@code id} from the page: fly to it and choose it. */
        void find(String id);

        /** The systems best matching {@code query}, for the search. */
        List<StarMap.Star> search(String query);

        /** The player went on with {@code world}. */
        void proceed(World world);
    }

    private static final float MARGIN = 40;
    /** The rail's width, where its top sits below the stage's, and how far its text is inset. */
    private static final float RAIL_WIDTH = 312;
    private static final float RAIL_TOP = 215;
    private static final float RAIL_PAD = 12;
    private static final float ROW_HEIGHT = 56;
    private static final float ROW_ICON = 40;
    private static final float CARD_WIDTH = 340;
    private static final float CARD_PAD = 20;
    private static final float CARD_ICON = 64;
    /** The most lines of a world's description the card shows. */
    private static final int DESCRIPTION_LINES = 6;
    private static final float CHIP_HEIGHT = 20;
    /** The room between the button's top and the card's bottom. */
    private static final float CARD_GAP = 24;
    /** How far left of the card the leader line turns toward the star. */
    private static final float LEADER = 28;
    /** A marker's ring across, and its dot. */
    private static final float MARKER = 34;
    private static final float MARKER_DOT = 6;
    private static final float ARROW = 14;
    private static final Color ROW_LIT = new Color(UiTheme.MINT.r, UiTheme.MINT.g, UiTheme.MINT.b, 0.08f);

    private final UiKit ui;
    private final SetupPaint paint;
    private final SetupImages images;
    private final StarMapView map;
    private final Listener listener;
    private final Label heading;
    private final Label subtitle;
    private final Label caption;
    private final Label hint;
    private final Label note;
    private final Actor rail = new Actor();
    private final UiKit.SearchField search;
    private final Table results;
    private final UiMenuList found;
    private final List<Row> rows = new ArrayList<>();
    private final Card card;
    private final UiButton proceed;
    private final List<Marker> markers = new ArrayList<>();
    private final Label arrowName;
    /** Each planet picture read so far, by its key. */
    private final Map<String, Texture> icons = new HashMap<>();
    /** The pictures asked for, read or not. */
    private final Set<String> asked = new HashSet<>();
    private final Vector2 device = new Vector2();
    private List<World> suggested = List.of();
    private boolean mercenary = true;
    private @Nullable World chosen;
    private boolean busy;
    private boolean failed;
    private float railTop;
    private float railBottom;
    /** Where the chosen world's star shows on the stage this frame, and whether it does. */
    private float starX;
    private float starY;
    private boolean starShown;
    /** Where the arrow to the chosen world sits, and which way it points, when its star is out of the open view. */
    private boolean arrowShown;
    private float arrowX;
    private float arrowY;
    private float arrowAngle;

    HomeWorldStep(UiKit ui, SetupPaint paint, SetupImages images, StarMapView map, Listener listener) {
        this.ui = ui;
        this.paint = paint;
        this.images = images;
        this.map = map;
        this.listener = listener;
        setTransform(false);
        heading = ui.label(UiTheme.upper(getText("NewCampaign.home.heading")), "hud-heading", 40, UiTheme.TEXT);
        subtitle = ui.label("", "hud-body", 16, SetupColors.SECOND);
        caption = ui.label(UiTheme.upper(getText("NewCampaign.home.suggested")), "hud-caption", 11,
              SetupColors.MUTED);
        hint = ui.label(getText("NewCampaign.home.controls"), "hud-body", 12, SetupColors.MUTED);
        note = ui.label("", "hud-body", 13, SetupColors.MUTED);
        note.setAlignment(Align.center);
        arrowName = ui.label("", "hud-name", 12, UiTheme.TEXT);
        for (Label label : new Label[] { heading, subtitle, caption, hint, note }) {
            label.setTouchable(Touchable.disabled);
            addActor(label);
        }
        // Clicks on the rail's panel are the rail's, not the map's under it
        rail.addListener(new ClickListener());
        addActor(rail);
        for (int i = 0; i < HomeWorldChoices.MOST; i++) {
            Row row = new Row();
            rows.add(row);
            addActor(row);
        }
        card = new Card();
        addActor(card);
        proceed = ui.button("button-primary", null, "", null);
        UiKit.size(proceed.getLabel(), UiTheme.CAPS_FONT, 16);
        UiKit.onChange(proceed, () -> {
            if (!busy && chosen != null) {
                listener.proceed(chosen);
            }
        });
        addActor(proceed);
        search = ui.search(getText("NewCampaign.home.search"), true);
        // The key that puts the keyboard here is not typed into it
        search.field.setTextFieldFilter((field, typed) -> typed != '/');
        UiKit.onChange(search.field, this::refind);
        addActor(search);
        results = ui.panel(true);
        found = new UiMenuList(ui, UiTheme.TOKEN_MENU_ROW);
        results.add(found).growX();
        results.setVisible(false);
        addActor(results);
        // Ahead of the field: the results' keys, and Esc to clear the search and then leave it
        search.addCaptureListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                Stage stage = getStage();
                if (stage == null || stage.getKeyboardFocus() != search.field) {
                    return false;
                }
                switch (keycode) {
                    case Input.Keys.ESCAPE -> {
                        if (search.field.getText().isEmpty()) {
                            stage.setKeyboardFocus(null);
                        } else {
                            search.field.setText("");
                        }
                    }
                    case Input.Keys.UP, Input.Keys.DOWN, Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER ->
                          found.keyDown(keycode);
                    default -> {
                        return false;
                    }
                }
                event.stop();
                return true;
            }
        });
        tell();
    }

    /**
     * Offers the worlds {@code offered} to a mercenary company when {@code forMercenaries}, else to a faction's force,
     * choosing {@code keep}, else the first.
     */
    void offer(List<World> offered, boolean forMercenaries, @Nullable World keep) {
        suggested = List.copyOf(offered);
        mercenary = forMercenaries;
        subtitle.setText(getText(forMercenaries ? "NewCampaign.home.subtitle.mercenary"
              : "NewCampaign.home.subtitle.faction"));
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).show(i < suggested.size() ? suggested.get(i) : null);
        }
        List<Icon> wanted = new ArrayList<>();
        for (World world : suggested) {
            wanted.add(world.icon());
        }
        read(wanted);
        for (Marker marker : markers) {
            marker.forget();
        }
        select(keep != null ? keep : suggested.isEmpty() ? null : suggested.get(0));
    }

    /** Chooses {@code world}, picked on the map or from the rail. */
    void select(@Nullable World world) {
        chosen = world;
        if (world != null) {
            List<Icon> wanted = new ArrayList<>();
            wanted.add(world.icon());
            read(wanted);
        }
        String name = world == null ? "" : world.name();
        proceed.setText(ui.cased("button", getFormattedText("NewCampaign.home.proceed", name)));
        proceed.setDisabled(busy || world == null);
        card.show(world);
        if (!failed) {
            tell();
        }
        place();
    }

    /** The world chosen, or null before any is. */
    @Nullable World chosen() {
        return chosen;
    }

    /** Chooses the next suggested world, or the one before when {@code by} is negative. */
    void cycle(int by) {
        if (suggested.isEmpty()) {
            return;
        }
        int at = chosen == null ? -1 : indexOf(chosen.id());
        int next = at < 0 ? (by > 0 ? 0 : suggested.size() - 1) : (at + by + suggested.size()) % suggested.size();
        listener.find(suggested.get(next).id());
    }

    /** Puts the keyboard in the search field. */
    void focusSearch() {
        Stage stage = getStage();
        if (stage != null) {
            stage.setKeyboardFocus(search.field);
        }
    }

    /** The systems the page marks on the map itself, whose names the map should leave out. */
    Set<String> marked() {
        Set<String> ids = new LinkedHashSet<>();
        for (World world : suggested) {
            ids.add(world.id());
        }
        if (chosen != null) {
            ids.add(chosen.id());
        }
        return ids;
    }

    /** Whether the page is waiting for the campaign to be built: it cannot go on again until it fails. */
    void busy(boolean waiting) {
        busy = waiting;
        failed = false;
        proceed.setDisabled(waiting || chosen == null);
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

    private void tell() {
        note.setColor(SetupColors.MUTED);
        note.setText(busy ? getText("NewCampaign.era.building") : "");
        place();
    }

    private int indexOf(String id) {
        for (int i = 0; i < suggested.size(); i++) {
            if (suggested.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    /** Reads the pictures in {@code wanted} not yet asked for, each atlas once. */
    private void read(List<Icon> wanted) {
        Map<File, List<Icon>> byFile = new LinkedHashMap<>();
        for (Icon icon : wanted) {
            if (icon != null && asked.add(icon.key())) {
                byFile.computeIfAbsent(icon.file(), file -> new ArrayList<>()).add(icon);
            }
        }
        for (Map.Entry<File, List<Icon>> atlas : byFile.entrySet()) {
            if (!atlas.getKey().isFile()) {
                continue;
            }
            List<int[]> boxes = new ArrayList<>();
            List<Consumer<Texture>> loaded = new ArrayList<>();
            for (Icon icon : atlas.getValue()) {
                boxes.add(icon.box());
                loaded.add(texture -> icons.put(icon.key(), texture));
            }
            images.load(SetupImages.crops(atlas.getKey(), boxes), true, loaded);
        }
    }

    private @Nullable Texture icon(@Nullable World world) {
        return world == null || world.icon() == null ? null : icons.get(world.icon().key());
    }

    private void refind() {
        found.clearChildren();
        String query = search.field.getText();
        if (query.isBlank()) {
            results.setVisible(false);
            return;
        }
        List<StarMap.Star> stars = listener.search(query);
        if (stars.isEmpty()) {
            ui.empty(found, getText("NewCampaign.home.noMatch"), true);
        }
        UiButton first = null;
        for (StarMap.Star star : stars) {
            UiButton row = found.item(star.name(), owner(star.owner()), null, false, true, () -> {
                search.field.setText("");
                Stage stage = getStage();
                if (stage != null) {
                    stage.setKeyboardFocus(null);
                }
                listener.find(star.id());
            });
            first = first == null ? row : first;
        }
        if (first != null) {
            found.highlight(first);
        }
        results.setVisible(true);
        place();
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
        SetupLayout.action(proceed, note, width);

        railTop = MathUtils.round(height - RAIL_TOP);
        float inner = RAIL_WIDTH - 2 * RAIL_PAD;
        search.setSize(inner, search.getPrefHeight());
        search.setPosition(MARGIN + RAIL_PAD, railTop - RAIL_PAD - search.getHeight());
        caption.pack();
        caption.setPosition(MARGIN + RAIL_PAD, MathUtils.round(search.getY() - 22 - caption.getHeight()));
        float rowTop = caption.getY() - 10;
        float floor = 40;
        int fit = (int) Math.max(0, Math.floor((rowTop - floor) / ROW_HEIGHT));
        int shown = Math.min(fit, suggested.size());
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            row.setVisible(i < shown);
            row.place(MARGIN + 6, rowTop - (i + 1) * ROW_HEIGHT, RAIL_WIDTH - 12, ROW_HEIGHT);
        }
        caption.setVisible(shown > 0);
        railBottom = shown > 0 ? rowTop - shown * ROW_HEIGHT - 6 : search.getY() - RAIL_PAD;
        rail.setBounds(MARGIN, railBottom, RAIL_WIDTH, railTop - railBottom);
        results.setWidth(inner);
        results.invalidate();
        float resultsHeight = Math.min(results.getPrefHeight(), search.getY() - floor);
        results.setBounds(search.getX(), search.getY() - 4 - resultsHeight, inner, resultsHeight);

        float cardWidth = Math.max(CARD_WIDTH, proceed.getWidth());
        float cardBottom = proceed.getTop() + CARD_GAP;
        // The card stands as high as the heading, beside it
        card.place(width - MARGIN - cardWidth, cardBottom, cardWidth, Math.max(0, heading.getTop() - cardBottom));

        hint.pack();
        hint.setPosition(MathUtils.round((width - hint.getWidth()) / 2), 18);
    }

    /**
     * Places the markers where the map shows their stars this frame, and fills {@code boxes} with where the page's
     * text, panels and markers sit, x, y, right and top in stage units, for the map's names to keep out of.
     */
    void keepOut(FloatArray boxes) {
        boxes.clear();
        float pad = 10;
        SetupLayout.keepOut(boxes, heading, subtitle, proceed, note);
        boxes.addAll(MARGIN - pad, railBottom - pad, MARGIN + RAIL_WIDTH + pad, railTop + pad);
        if (card.isVisible()) {
            boxes.addAll(card.getX() - pad, card.getY() - pad, card.getRight() + pad, card.getTop() + pad);
        }
        boxes.addAll(hint.getX() - pad, hint.getY() - pad, hint.getRight() + pad, hint.getTop() + pad);
        project();
        for (Marker marker : markers) {
            if (marker.shown) {
                boxes.addAll(marker.x - MARKER / 2 - 8, marker.y - 24, marker.right + 24, marker.y + 22);
            }
        }
        if (arrowShown) {
            boxes.addAll(Math.min(arrowX - ARROW, arrowName.getX()) - pad,
                  Math.min(arrowY - ARROW, arrowName.getY()) - pad,
                  Math.max(arrowX + ARROW, arrowName.getRight()) + pad,
                  Math.max(arrowY + ARROW, arrowName.getTop()) + pad);
        }
    }

    /** Where each marked world's star shows on the stage, and where the arrow to the chosen one goes. */
    private void project() {
        float width = getWidth();
        float height = getHeight();
        List<World> marked = new ArrayList<>(suggested);
        if (chosen != null && indexOf(chosen.id()) < 0) {
            marked.add(chosen);
        }
        while (markers.size() < marked.size()) {
            markers.add(new Marker());
        }
        float squash = Math.max(0.25f, MathUtils.sinDeg(map.pitch()));
        starShown = false;
        for (int i = 0; i < markers.size(); i++) {
            Marker marker = markers.get(i);
            World world = i < marked.size() ? marked.get(i) : null;
            marker.show(world, world != null && chosen != null && world.id().equals(chosen.id()), squash);
            if (world == null || !map.device(world.id(), device)) {
                marker.shown = false;
                continue;
            }
            marker.x = (device.x + 1) / 2 * width;
            marker.y = (device.y + 1) / 2 * height;
            marker.shown = marker.x > -100 && marker.x < width + 100 && marker.y > -40
                  && marker.y < railTop + 40 && !under(marker.x, marker.y);
            marker.right = marker.x + MARKER / 2 + 10 + Math.max(marker.name.getPrefWidth(),
                  marker.tag.getPrefWidth());
            if (marker.chosen && marker.shown) {
                starShown = true;
                starX = marker.x;
                starY = marker.y;
            }
        }
        // The open view: between the rail and the card, over the hint and under the heading
        float left = MARGIN + RAIL_WIDTH + 40;
        float right = card.isVisible() ? card.getX() - 60 : width - 60;
        float bottom = 70;
        float top = railTop;
        arrowShown = false;
        if (chosen == null || right <= left || top <= bottom) {
            return;
        }
        if (starShown && starX > left && starX < right && starY > bottom && starY < top) {
            return;
        }
        float middleX = (left + right) / 2;
        float middleY = (bottom + top) / 2;
        float dx;
        float dy;
        if (map.device(chosen.id(), device)) {
            dx = (device.x + 1) / 2 * width - middleX;
            dy = (device.y + 1) / 2 * height - middleY;
        } else {
            // Behind the camera: which way it lies over the plane, turned as the camera is
            double east = chosen.x() - map.focusX();
            double north = chosen.y() - map.focusY();
            float cos = MathUtils.cosDeg(map.yaw());
            float sin = MathUtils.sinDeg(map.yaw());
            dx = (float) (east * cos + north * sin);
            dy = (float) (-east * sin + north * cos);
        }
        float length = (float) Math.hypot(dx, dy);
        if (length < 1) {
            return;
        }
        dx /= length;
        dy /= length;
        float reach = Math.min(Math.abs(dx) < 1e-4f ? Float.MAX_VALUE : (right - left) / 2 / Math.abs(dx),
              Math.abs(dy) < 1e-4f ? Float.MAX_VALUE : (top - bottom) / 2 / Math.abs(dy));
        arrowShown = true;
        arrowX = middleX + dx * reach;
        arrowY = middleY + dy * reach;
        arrowAngle = MathUtils.atan2(dy, dx) * MathUtils.radiansToDegrees;
        arrowName.setText(UiTheme.upper(chosen.name()));
        arrowName.pack();
        arrowName.setPosition(MathUtils.round(arrowX - dx * 24 - arrowName.getWidth() / 2),
              MathUtils.round(arrowY - dy * 24 - arrowName.getHeight() / 2));
    }

    /** Whether a marker at ({@code x}, {@code y}) would sit under the rail or the card. */
    private boolean under(float x, float y) {
        float reach = MARKER / 2 + 6;
        if (x + reach > MARGIN && x - reach < MARGIN + RAIL_WIDTH && y + reach > railBottom && y - reach < railTop) {
            return true;
        }
        return card.isVisible() && x + reach > card.getX() && x - reach < card.getRight() && y + reach > card.getY()
              && y - reach < card.getTop();
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        float alpha = parentAlpha * getColor().a;
        SetupLayout.shade(paint, batch, alpha, heading, proceed);
        for (Marker marker : markers) {
            marker.draw(batch, alpha);
        }
        if (arrowShown) {
            paint.arrow(batch, UiTheme.MINT, alpha, arrowX, arrowY, ARROW, arrowAngle);
            arrowName.draw(batch, alpha);
        }
        if (card.isVisible() && chosen != null && starShown && starX < card.getX() - LEADER - 24 && starY > 0
              && starY < getHeight()) {
            float fromY = MathUtils.round(card.leaderY());
            float turnX = card.getX() - LEADER;
            float toX = starX + MARKER / 2 + 6;
            Color line = SetupColors.mix(SetupColors.CONTROL, UiTheme.MINT, 0.5f);
            float y = MathUtils.round(starY);
            paint.rect(batch, line, alpha * 0.8f, turnX, fromY, LEADER, 1);
            paint.rect(batch, line, alpha * 0.8f, turnX, Math.min(fromY, y), 1, Math.abs(fromY - y) + 1);
            if (toX < turnX) {
                paint.rect(batch, line, alpha * 0.8f, toX, y, turnX - toX, 1);
            }
            paint.rect(batch, UiTheme.MINT, alpha, card.getX() - 3, fromY - 2, 5, 5);
        }
        // The rail's panel, under its rows
        paint.rect(batch, SetupColors.PANEL, alpha, MARGIN, railBottom, RAIL_WIDTH, railTop - railBottom);
        paint.frame(batch, SetupColors.SUBTLE, alpha, MARGIN, railBottom, RAIL_WIDTH, railTop - railBottom, 1);
        if (caption.isVisible()) {
            paint.rect(batch, SetupColors.SUBTLE, alpha, MARGIN + RAIL_PAD, caption.getY() - 6,
                  RAIL_WIDTH - 2 * RAIL_PAD, 1);
        }
        super.draw(batch, parentAlpha);
    }

    /**
     * What the page calls a world's standing, briefly for the rail or in full: its hiring hall for a mercenary, its
     * capital first for a faction's force.
     */
    private String standing(World world, boolean briefly) {
        String hall = world.hall() > 0
              ? getText("NewCampaign.home." + (briefly ? "hall." : "hallTag.") + world.hall()) : "";
        String capital = world.capital() > 0 ? getText("NewCampaign.home.capital." + world.capital()) : "";
        if (mercenary || capital.isEmpty() || world.capital() < 2 && !hall.isEmpty()) {
            return hall.isEmpty() ? capital : hall;
        }
        return capital;
    }

    private static String owner(@Nullable String owner) {
        return owner == null || owner.isBlank() ? getText("NewCampaign.home.unclaimed") : owner;
    }

    /** {@code people} in words: billions and millions to a place or two, fewer in full. */
    static String population(long people) {
        if (people <= 0) {
            return getText("NewCampaign.home.unknown");
        }
        if (people >= 1_000_000_000L) {
            return getFormattedText("NewCampaign.home.billions", new DecimalFormat("0.##").format(people / 1e9));
        }
        if (people >= 1_000_000L) {
            return getFormattedText("NewCampaign.home.millions",
                  new DecimalFormat(people >= 10_000_000L ? "0" : "0.#").format(people / 1e6));
        }
        return NumberFormat.getIntegerInstance().format(people);
    }

    /** Cuts {@code text} at a word so the wrapped {@code label} stays within {@code room}, ending it in an ellipsis. */
    private static void clamp(Label label, String text, float room) {
        label.setText(text);
        label.invalidate();
        if (label.getPrefHeight() <= room) {
            return;
        }
        String[] words = text.split(" ");
        int low = 0;
        int high = words.length;
        while (low < high) {
            int middle = (low + high + 1) / 2;
            label.setText(String.join(" ", Arrays.copyOf(words, middle)) + "\u2026");
            label.invalidate();
            if (label.getPrefHeight() <= room) {
                low = middle;
            } else {
                high = middle - 1;
            }
        }
        label.setText(String.join(" ", Arrays.copyOf(words, low)).replaceAll("[,;:.]$", "") + "\u2026");
        label.invalidate();
    }

    /** A suggested world in the rail: its picture, name, owner and standing. */
    private final class Row extends Group {
        private final Label name;
        private final Label owner;
        private final Label tag;
        private final ClickListener click;
        private @Nullable World world;
        private float lit;
        private float hover;

        Row() {
            setTransform(false);
            name = ui.label("", "hud-name", 15, SetupColors.SECOND);
            owner = ui.label("", "hud-body", 12, SetupColors.MUTED);
            tag = ui.label("", "hud-body", 12, SetupColors.MUTED);
            for (Label label : new Label[] { name, owner, tag }) {
                label.setTouchable(Touchable.disabled);
                label.setEllipsis(true);
                addActor(label);
            }
            click = new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (world == null) {
                        return;
                    }
                    if (getTapCount() > 1 && chosen != null && chosen.id().equals(world.id()) && !busy) {
                        listener.proceed(world);
                    } else {
                        listener.find(world.id());
                    }
                }
            };
            addListener(click);
        }

        void show(@Nullable World shown) {
            world = shown;
            if (shown == null) {
                return;
            }
            name.setText(UiTheme.upper(shown.name()));
            // A faction's worlds are all its own: what tells them apart is their hall, or how many live there
            if (mercenary) {
                owner.setText(HomeWorldStep.owner(shown.owner()));
            } else if (shown.hall() > 0 && shown.capital() > 0) {
                owner.setText(getText("NewCampaign.home.hallTag." + shown.hall()));
            } else {
                owner.setText(getFormattedText("NewCampaign.home.peopleLine", population(shown.people())));
            }
            tag.setText(standing(shown, true));
        }

        void place(float x, float y, float width, float height) {
            setBounds(MathUtils.round(x), MathUtils.round(y), width, height);
            if (world == null) {
                return;
            }
            float textX = 8 + ROW_ICON + 12;
            tag.pack();
            tag.setPosition(MathUtils.round(width - 10 - tag.getWidth()), MathUtils.round(height / 2 + 2));
            name.pack();
            name.setWidth(Math.min(name.getPrefWidth(), tag.getX() - 8 - textX));
            name.setPosition(textX, MathUtils.round(height / 2 + 1));
            owner.pack();
            owner.setWidth(Math.min(owner.getPrefWidth(), width - 10 - textX));
            owner.setPosition(textX, MathUtils.round(height / 2 - 3 - owner.getHeight()));
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            boolean on = world != null && chosen != null && chosen.id().equals(world.id());
            lit = SetupColors.ease(lit, on ? 1 : 0, delta);
            hover = SetupColors.ease(hover, click.isOver() ? 1 : 0, delta);
            name.setColor(SetupColors.mix(SetupColors.SECOND, UiTheme.TEXT, Math.max(lit, hover)));
            tag.setColor(SetupColors.mix(SetupColors.MUTED, UiTheme.MINT, lit));
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float width = getWidth();
            float height = getHeight();
            paint.rect(batch, SetupColors.HOVER, parentAlpha * hover * (1 - lit), x, y, width, height);
            paint.rect(batch, ROW_LIT, parentAlpha * lit, x, y, width, height);
            Texture texture = icon(world);
            float iconY = y + (height - ROW_ICON) / 2;
            if (texture != null) {
                paint.image(batch, texture, Color.WHITE, parentAlpha, x + 8, iconY, ROW_ICON, ROW_ICON);
            } else {
                paint.dot(batch, SetupColors.SUBTLE, parentAlpha, x + 8 + ROW_ICON / 2, iconY + ROW_ICON / 2,
                      ROW_ICON - 8, true);
            }
            super.draw(batch, parentAlpha);
            paint.frame(batch, UiTheme.MINT, parentAlpha * lit, x, y, width, height, 1);
        }
    }

    /** What the chosen world is like: its picture, name, owner and standing, a few facts and what is told of it. */
    private final class Card extends Group {
        private final Label name;
        private final Label owner;
        private final Label chip;
        private final Label[] captions = new Label[4];
        private final Label[] values = new Label[4];
        private final Label description;
        private String told = "";
        /** Where the dividers run, above the card's bottom; 0 for none. */
        private float divider;
        private float secondDivider;

        Card() {
            setTransform(false);
            setTouchable(Touchable.enabled);
            name = ui.label("", "hud-heading", 26, UiTheme.TEXT);
            name.setWrap(true);
            owner = ui.label("", "hud-body", 13, SetupColors.SECOND);
            owner.setWrap(true);
            chip = ui.label("", "hud-caption", 10.5f, UiTheme.MINT);
            description = ui.label("", "hud-body", 13, SetupColors.SECOND);
            description.setWrap(true);
            String[] keys = { "population", "gravity", "water", "star" };
            for (int i = 0; i < 4; i++) {
                captions[i] = ui.label(UiTheme.upper(getText("NewCampaign.home." + keys[i])), "hud-caption", 10,
                      SetupColors.MUTED);
                values[i] = ui.label("", "hud-body", 15, UiTheme.TEXT);
            }
            List<Label> all = new ArrayList<>(List.of(name, owner, chip, description));
            all.addAll(Arrays.asList(captions));
            all.addAll(Arrays.asList(values));
            for (Label label : all) {
                label.setTouchable(Touchable.disabled);
                addActor(label);
            }
            // Clicks on the card are the card's, not the map's under it
            addListener(new ClickListener());
        }

        void show(@Nullable World world) {
            setVisible(world != null);
            if (world == null) {
                return;
            }
            name.setText(UiTheme.upper(world.name()));
            owner.setText(HomeWorldStep.owner(world.owner()));
            chip.setText(UiTheme.upper(standing(world, false)));
            String unknown = getText("NewCampaign.home.unknown");
            values[0].setText(population(world.people()));
            values[1].setText(world.gravity() == null ? unknown
                  : getFormattedText("NewCampaign.home.gravityValue",
                  new DecimalFormat("0.##").format(world.gravity())));
            values[2].setText(world.water() == null ? unknown
                  : getFormattedText("NewCampaign.home.waterValue", String.valueOf(world.water())));
            values[3].setText(world.star().isBlank() ? unknown : world.star());
            told = world.description();
        }

        /** Where the leader line leaves the card: level with the middle of its picture. */
        float leaderY() {
            return getY() + getHeight() - CARD_PAD - CARD_ICON / 2;
        }

        /** Lays the card out with its bottom at {@code y}, as tall as it needs up to {@code room}. */
        void place(float x, float y, float width, float room) {
            float inner = width - 2 * CARD_PAD;
            float textX = CARD_PAD + CARD_ICON + 16;
            float textWidth = width - textX - CARD_PAD;
            UiKit.size(name, "hud-heading", 26);
            name.setWidth(textWidth);
            name.invalidate();
            if (name.getPrefHeight() > 40) {
                UiKit.size(name, "hud-heading", 20);
                name.invalidate();
            }
            name.setHeight(name.getPrefHeight());
            owner.setWidth(textWidth);
            owner.invalidate();
            owner.setHeight(owner.getPrefHeight());
            chip.pack();
            boolean chipped = chip.getText().length() > 0;
            float head = name.getHeight() + 2 + owner.getHeight() + (chipped ? 10 + CHIP_HEIGHT : 0);
            // Distances from the card's top
            float dividerAt = CARD_PAD + Math.max(CARD_ICON, head) + 18;
            float factsAt = dividerAt + 18;
            float rowHeight = 0;
            for (int i = 0; i < 4; i++) {
                captions[i].pack();
                values[i].pack();
                rowHeight = Math.max(rowHeight, captions[i].getHeight() + 4 + values[i].getHeight());
            }
            float secondAt = factsAt + 2 * rowHeight + 14 + 18;
            float textAt = secondAt + 18;
            description.setWidth(inner);
            description.setText(told);
            description.invalidate();
            float natural = told.isEmpty() ? secondAt - 18 + CARD_PAD
                  : textAt + Math.min(description.getPrefHeight(), DESCRIPTION_LINES * description.getStyle().font
                  .getLineHeight() + 1) + CARD_PAD;
            float height = MathUtils.round(Math.min(room, natural));
            setBounds(MathUtils.round(x), MathUtils.round(y), width, height);
            name.setPosition(textX, MathUtils.round(height - CARD_PAD - name.getHeight() + 4));
            owner.setPosition(textX, MathUtils.round(name.getY() - 2 - owner.getHeight()));
            chip.setPosition(textX + 8,
                  MathUtils.round(owner.getY() - 10 - CHIP_HEIGHT + (CHIP_HEIGHT - chip.getHeight()) / 2));
            for (int i = 0; i < 4; i++) {
                float columnX = CARD_PAD + (i % 2) * inner / 2;
                float rowTop = height - factsAt - (i / 2) * (rowHeight + 14);
                captions[i].setPosition(columnX, MathUtils.round(rowTop - captions[i].getHeight()));
                values[i].setPosition(columnX, MathUtils.round(captions[i].getY() - 4 - values[i].getHeight()));
                captions[i].setVisible(rowTop - rowHeight >= CARD_PAD);
                values[i].setVisible(captions[i].isVisible());
            }
            divider = height - dividerAt > CARD_PAD ? height - dividerAt : 0;
            float room2 = Math.min(height - textAt - CARD_PAD, DESCRIPTION_LINES * description.getStyle().font
                  .getLineHeight() + 1);
            boolean describes = !told.isEmpty() && room2 >= description.getStyle().font.getLineHeight();
            description.setVisible(describes);
            secondDivider = describes ? height - secondAt : 0;
            if (describes) {
                clamp(description, told, room2);
                description.setHeight(description.getPrefHeight());
                description.setPosition(CARD_PAD, MathUtils.round(height - textAt - description.getHeight()));
            }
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
            Texture texture = icon(chosen);
            float iconY = y + height - CARD_PAD - CARD_ICON;
            if (texture != null) {
                paint.image(batch, texture, Color.WHITE, parentAlpha, x + CARD_PAD, iconY, CARD_ICON, CARD_ICON);
            } else {
                paint.dot(batch, SetupColors.SUBTLE, parentAlpha, x + CARD_PAD + CARD_ICON / 2,
                      iconY + CARD_ICON / 2, CARD_ICON - 12, true);
            }
            if (chip.getText().length() > 0) {
                paint.frame(batch, UiTheme.MINT, parentAlpha * 0.7f, x + chip.getX() - 8,
                      y + chip.getY() - (CHIP_HEIGHT - chip.getHeight()) / 2, chip.getWidth() + 16, CHIP_HEIGHT, 1);
            }
            if (divider > 0) {
                paint.rect(batch, SetupColors.SUBTLE, parentAlpha, x + CARD_PAD, y + divider, width - 2 * CARD_PAD,
                      1);
            }
            if (secondDivider > 0) {
                paint.rect(batch, SetupColors.SUBTLE, parentAlpha, x + CARD_PAD, y + secondDivider,
                      width - 2 * CARD_PAD, 1);
            }
            super.draw(batch, parentAlpha);
        }
    }

    /** A world ringed on the map: its star's ring and dot, its name and its standing beside it. */
    private final class Marker {
        final Label name = ui.label("", "hud-name", 13, UiTheme.TEXT);
        final Label tag = ui.label("", "hud-caption", 9.5f, UiTheme.MINT);
        boolean shown;
        boolean chosen;
        float x;
        float y;
        float right;
        private float squash = 1;
        private @Nullable String id;

        /** Rewrites its name and standing next time, as the worlds offered may stand differently now. */
        void forget() {
            id = null;
        }

        void show(@Nullable World world, boolean isChosen, float tilt) {
            squash = tilt;
            chosen = isChosen;
            if (world == null) {
                id = null;
                return;
            }
            if (!world.id().equals(id)) {
                id = world.id();
                name.setText(UiTheme.upper(world.name()));
                tag.setText(UiTheme.upper(standing(world, false)));
                name.pack();
                tag.pack();
            }
        }

        void draw(Batch batch, float alpha) {
            if (!shown || id == null) {
                return;
            }
            float strength = chosen ? 1 : 0.6f;
            float ringWidth = chosen ? MARKER + 6 : MARKER;
            float ringHeight = ringWidth * squash;
            paint.spot(batch, SetupColors.BASE, alpha * 0.5f, x - ringWidth, y - ringHeight, ringWidth * 2,
                  ringHeight * 2);
            paint.hoop(batch, UiTheme.MINT, alpha * strength, x - ringWidth / 2, y - ringHeight / 2, ringWidth,
                  ringHeight);
            paint.dot(batch, UiTheme.MINT, alpha * strength, x, y, MARKER_DOT, true);
            if (chosen) {
                float boxWidth = ringWidth + 14;
                float boxHeight = ringHeight + 14;
                paint.ticks(batch, UiTheme.MINT, alpha, x - boxWidth / 2, y - boxHeight / 2, boxWidth, boxHeight, 7,
                      2);
            }
            float textX = MathUtils.round(x + ringWidth / 2 + 10);
            name.setPosition(textX, MathUtils.round(y + 1));
            name.setColor(chosen ? UiTheme.TEXT : SetupColors.SECOND);
            name.draw(batch, alpha);
            if (tag.getText().length() > 0) {
                tag.setPosition(textX, MathUtils.round(y - 2 - tag.getHeight()));
                tag.getColor().a = chosen ? 1 : 0.75f;
                tag.draw(batch, alpha);
            }
        }
    }
}
