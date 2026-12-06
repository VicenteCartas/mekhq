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

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.FloatArray;
import jakarta.annotation.Nullable;
import megamek.client.ui.gdx.UiTheme;
import mekhq.gui.model.view.StarMap;

/**
 * Writes the star map's system names beside their stars, outlined against the dark, in stage units so they follow
 * the GUI scale: capitals larger, each at the strength the map fades it to. A name that would overlap one already
 * written gives way and fades out. GPU thread.
 */
final class StarLabels implements Disposable {
    /** The names' sizes: a realm's capital, a region's, and every other. */
    private static final float[] SIZES = { 16, 13.5f, 12 };
    private static final float BORDER = 1.5f;
    private static final float REALM_SIZE = 19;
    private static final float REALM_ALPHA = 0.7f;
    /** How far right of its star, and above, a name sits, in stage units. */
    private static final float OFFSET_X = 7;
    private static final float OFFSET_Y = 4;
    private static final float GAP = 3;
    /** How far apart a realm name's letters sit, and its lines, as shares of its size. */
    private static final float TRACKING = 0.3f;
    private static final float REALM_LEADING = 1.35f;
    /** How fast, a share a second, a realm's name fades in when it has room and out when it loses it. */
    private static final float REALM_FADE = 3;
    /** How much of its territory's width a name may take on one line before it breaks onto two. */
    private static final float REALM_BREAK = 0.8f;
    /** The least room between two realms' names. */
    private static final float REALM_GAP = 10;
    /** The least room between a realm's name and the page's edges. */
    private static final float PAGE_MARGIN = 16;
    private static final String EMBLEM_KEY = "#emblem";
    /** A realm's emblem's size, how strong it shows against the realm's name, and its gap below the name. */
    private static final float EMBLEM_SIZE = 40;
    private static final float EMBLEM_ALPHA = 0.85f;
    private static final float EMBLEM_GAP = 6;
    private static final Color OUTLINE = new Color(0.01f, 0.015f, 0.03f, 0.85f);

    private final SpriteBatch batch = new SpriteBatch();
    private final BitmapFont[] fonts = new BitmapFont[SIZES.length];
    private final BitmapFont[] outlines = new BitmapFont[SIZES.length];
    private final BitmapFont realmFont;
    private final FactionEmblems emblems = new FactionEmblems();
    private int year;
    private final GlyphLayout layout = new GlyphLayout();
    private final Vector2 at = new Vector2();
    private final Color tint = new Color();
    /** The boxes written this frame: x, y, right, top. */
    private final FloatArray placed = new FloatArray();
    /** The realms' names written this frame, which only the most prominent system names may overlap. */
    private final FloatArray realms = new FloatArray();
    /** The boxes this frame's names keep out of. */
    private final FloatArray kept = new FloatArray();
    /** How far each realm's name has faded in, by name, 0 to 1. */
    private final Map<String, Float> realmShown = new HashMap<>();
    /** The systems whose names someone else writes. */
    private Set<String> skipped = Set.of();

    StarLabels(UiTheme theme) {
        for (int i = 0; i < SIZES.length; i++) {
            fonts[i] = theme.font("starmap-label-" + i, UiTheme.ROBOTO, SIZES[i]);
            outlines[i] = theme.font("starmap-label-outline-" + i, UiTheme.ROBOTO, SIZES[i], BORDER);
        }
        realmFont = theme.font("starmap-realm", UiTheme.ROBOTO, REALM_SIZE);
    }

    /** Leaves the names of the systems {@code ids} to whoever marks them. */
    void skip(Set<String> ids) {
        skipped = ids;
    }

    /** Writes {@code view}'s names over the stage {@code stage} draws to. */
    void draw(StarMapView view, Stage stage) {
        draw(view, stage, null);
    }

    /**
     * Writes {@code view}'s names over the stage {@code stage} draws to, clear of the boxes in {@code keepOut} (x, y,
     * right, top in stage units, as the page's text sits): a system's name there gives way and fades, and a realm's
     * name there is left out.
     */
    void draw(StarMapView view, Stage stage, @Nullable FloatArray keepOut) {
        placed.clear();
        realms.clear();
        kept.clear();
        if (keepOut != null) {
            placed.addAll(keepOut);
            kept.addAll(keepOut);
        }
        emblems.upload();
        LocalDate date = view.shownDate();
        year = date == null ? 0 : date.getYear();
        batch.setProjectionMatrix(stage.getCamera().combined);
        batch.begin();
        view.realmNames((name, code, rgb, x, y, span, alpha) -> realm(stage, name, code, rgb, x, y, span, alpha));
        view.labels((star, x, y, tier, alpha, wanted) -> write(stage, star, x, y, tier, alpha, wanted));
        batch.end();
    }

    /**
     * Writes a realm's name in wide-tracked capitals, faint, in its colour, with the faction's emblem, once read, under
     * it, the two centred on (x, y) in the middle of its territory. A name that would fill most of its territory's
     * width breaks onto two lines, and one that still runs well past it fades away; one that would cross the page or
     * a larger realm's name fades out where
     * it stands, so no name ever moves over the map.
     */
    private void realm(Stage stage, String name, String code, int rgb, float x, float y, float span, float alpha) {
        String text = name.toUpperCase(Locale.ROOT);
        float scale = stage.getWidth() / Math.max(1, Gdx.graphics.getWidth());
        float room = span * scale;
        String[] lines = { text };
        float width = tracked(text);
        float fits = fits(room, width);
        int split = splitAt(text);
        if (width > room * REALM_BREAK && split > 0) {
            lines = new String[] { text.substring(0, split), text.substring(split + 1) };
            width = Math.max(tracked(lines[0]), tracked(lines[1]));
            fits = fits(room, width);
        }
        Texture emblem = year == 0 ? null : emblems.emblem(code, year);
        float nameHeight = REALM_SIZE + (lines.length - 1) * REALM_SIZE * REALM_LEADING;
        float block = nameHeight + (emblem == null ? 0 : EMBLEM_GAP + EMBLEM_SIZE);
        stage.screenToStageCoordinates(at.set(x, y));
        float middle = at.x;
        float top = at.y + block / 2;
        float left = middle - width / 2;
        float emblemLeft = middle - EMBLEM_SIZE / 2;
        boolean onPage = left >= PAGE_MARGIN && left + width <= stage.getWidth() - PAGE_MARGIN;
        boolean free = fits > 0 && onPage && clear(kept, left, top - nameHeight, left + width, top)
              && clear(realms, left - REALM_GAP, top - block - REALM_GAP, left + width + REALM_GAP, top + REALM_GAP);
        boolean emblemFree = free && emblem != null
              && clear(kept, emblemLeft, top - block, emblemLeft + EMBLEM_SIZE, top - nameHeight);
        float strength = alpha * fits * fade(name, free);
        float emblemStrength = alpha * fits * fade(name + EMBLEM_KEY, emblemFree);
        if (free) {
            realms.addAll(left, top - block, left + width, top);
        }
        if (strength < 0.01f && emblemStrength < 0.01f) {
            return;
        }
        tint.set(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f, 1);
        tint.lerp(Color.WHITE, 0.35f);
        tint.a = REALM_ALPHA * strength;
        realmFont.setColor(tint);
        float tracking = REALM_SIZE * TRACKING;
        float baseline = top;
        for (String line : lines) {
            float lineLeft = middle - tracked(line) / 2;
            for (int i = 0; i < line.length(); i++) {
                layout.setText(realmFont, line, i, i + 1, tint, 0, Align.left, false, null);
                realmFont.draw(batch, layout, lineLeft, baseline);
                lineLeft += layout.width + tracking;
            }
            baseline -= REALM_SIZE * REALM_LEADING;
        }
        if (emblem != null && emblemStrength >= 0.01f) {
            float emblemTop = top - nameHeight - EMBLEM_GAP;
            tint.a = REALM_ALPHA * EMBLEM_ALPHA * emblemStrength;
            batch.setColor(tint);
            batch.draw(emblem, emblemLeft, emblemTop - EMBLEM_SIZE, EMBLEM_SIZE, EMBLEM_SIZE);
            batch.setColor(Color.WHITE);
        }
    }

    /**
     * Steps how far the name or emblem under {@code key} has faded in toward shown when {@code free}, else hidden,
     * and returns it eased.
     */
    private float fade(String key, boolean free) {
        float step = REALM_FADE * Math.min(Gdx.graphics.getDeltaTime(), 0.1f);
        float shown = MathUtils.clamp(realmShown.getOrDefault(key, 0f) + (free ? step : -step), 0, 1);
        realmShown.put(key, shown);
        return shown * shown * (3 - 2 * shown);
    }

    /** How wide {@code text} runs in the realms' wide-tracked capitals. */
    private float tracked(String text) {
        float tracking = REALM_SIZE * TRACKING;
        float width = 0;
        for (int i = 0; i < text.length(); i++) {
            layout.setText(realmFont, text, i, i + 1, Color.WHITE, 0, Align.left, false, null);
            width += layout.width + (i + 1 < text.length() ? tracking : 0);
        }
        return width;
    }

    /**
     * How fully a name {@code width} wide shows over a territory {@code room} wide where it sits, 0 to 1: fully while
     * it runs a little past the edges, not at all once it runs well past them.
     */
    private static float fits(float room, float width) {
        return MathUtils.clamp((room - width * 0.5f) / (width * 0.25f), 0, 1);
    }

    /** The space nearest the middle of {@code text}, where it breaks onto two lines, or -1 when it has none. */
    private static int splitAt(String text) {
        int best = -1;
        for (int i = text.indexOf(' '); i >= 0; i = text.indexOf(' ', i + 1)) {
            if (best < 0 || Math.abs(i * 2 - text.length()) < Math.abs(best * 2 - text.length())) {
                best = i;
            }
        }
        return best;
    }

    private boolean write(Stage stage, StarMap.Star star, float x, float y, int tier, float alpha, boolean wanted) {
        if (skipped.contains(star.id())) {
            return false;
        }
        int size = switch (star.settled() ? star.capital() : 0) {
            case 3 -> 0;
            case 2 -> 1;
            default -> 2;
        };
        BitmapFont font = fonts[size];
        stage.screenToStageCoordinates(at.set(x, y));
        layout.setText(font, star.name());
        float left = at.x + OFFSET_X;
        float top = at.y + OFFSET_Y + layout.height;
        float right = left + layout.width;
        float bottom = top - layout.height;
        boolean free = wanted && clear(placed, left, bottom, right, top) && (tier <= 1 || clear(realms, left, bottom,
              right, top));
        if (free) {
            placed.addAll(left, bottom, right, top);
        }
        if (alpha < 0.01f) {
            return free;
        }
        boolean marked = tier == 0;
        float strength = alpha * alpha * (3 - 2 * alpha);
        BitmapFont outline = outlines[size];
        outline.setColor(OUTLINE.r, OUTLINE.g, OUTLINE.b, OUTLINE.a * strength);
        outline.draw(batch, star.name(), left - BORDER, top);
        int rgb = star.rgb();
        tint.set(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f, 1);
        // Owner colours run dark; names stay readable lifted most of the way to white
        tint.lerp(Color.WHITE, marked ? 0.85f : (size == 0 ? 0.45f : 0.55f));
        tint.a = (marked || size == 0 ? 1 : 0.8f) * strength;
        font.setColor(tint);
        font.draw(batch, star.name(), left, top);
        return free;
    }

    /** Whether the box from (left, bottom) to (right, top) keeps clear of every box in {@code boxes}. */
    private static boolean clear(FloatArray boxes, float left, float bottom, float right, float top) {
        for (int i = 0; i < boxes.size; i += 4) {
            if (left < boxes.get(i + 2) + GAP && right + GAP > boxes.get(i) && bottom < boxes.get(i + 3) + GAP
                  && top + GAP > boxes.get(i + 1)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void dispose() {
        batch.dispose();
        emblems.dispose();
    }
}
