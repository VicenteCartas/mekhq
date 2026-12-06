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
import java.util.Locale;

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
    private static final float REALM_SIZE = 22;
    private static final float REALM_ALPHA = 0.7f;
    /** How far right of its star, and above, a name sits, in stage units. */
    private static final float OFFSET_X = 7;
    private static final float OFFSET_Y = 4;
    private static final float GAP = 3;
    /** How far apart a realm name's letters sit, and its lines, as shares of its size. */
    private static final float TRACKING = 0.35f;
    private static final float REALM_LEADING = 1.35f;
    /** The ways a realm's name may move off its middle to keep clear, x and y, as shares of how far it may go. */
    private static final float[] NUDGES = { 0, 0, 0, 1, 0, -1, 1, 0, -1, 0, 1, 1, -1, 1, 1, -1, -1, -1 };
    /** A realm's emblem's size, how strong it shows against the realm's name, and its gap below the name. */
    private static final float EMBLEM_SIZE = 46;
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

    StarLabels(UiTheme theme) {
        for (int i = 0; i < SIZES.length; i++) {
            fonts[i] = theme.font("starmap-label-" + i, UiTheme.ROBOTO, SIZES[i]);
            outlines[i] = theme.font("starmap-label-outline-" + i, UiTheme.ROBOTO, SIZES[i], BORDER);
        }
        realmFont = theme.font("starmap-realm", UiTheme.ROBOTO, REALM_SIZE);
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
        view.realmNames((name, code, rgb, xs, ys, count, span, alpha) -> realm(stage, name, code, rgb, xs, ys, count,
              span, alpha));
        view.labels((star, x, y, tier, alpha, wanted) -> write(stage, star, x, y, tier, alpha, wanted));
        batch.end();
    }

    /**
     * Writes a realm's name in wide-tracked capitals centred on (x, y), faint, in its colour; it fades away when it
     * would run far past its territory, breaking onto two lines first, and moves a little within it to keep clear of
     * the page and the other realms' names. The faction's emblem, once read, hangs under the name.
     */
    private void realm(Stage stage, String name, String code, int rgb, float[] xs, float[] ys, int count, float span,
          float alpha) {
        String text = name.toUpperCase(Locale.ROOT);
        float scale = stage.getWidth() / Math.max(1, Gdx.graphics.getWidth());
        float room = span * scale * 2.2f;
        String[] lines = { text };
        float width = tracked(text);
        float fits = fits(room, width);
        int split = splitAt(text);
        if (fits < 1 && split > 0) {
            String[] broken = { text.substring(0, split), text.substring(split + 1) };
            float brokenWidth = Math.max(tracked(broken[0]), tracked(broken[1]));
            if (fits(room, brokenWidth) > fits) {
                lines = broken;
                width = brokenWidth;
                fits = fits(room, brokenWidth);
            }
        }
        float strength = alpha * fits;
        if (strength < 0.01f) {
            return;
        }
        tint.set(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f, 1);
        tint.lerp(Color.WHITE, 0.35f);
        tint.a = REALM_ALPHA * strength;
        realmFont.setColor(tint);
        // Below one of the realm's central systems, clear of its capital's name
        float middle = 0;
        float top = 0;
        float nameHeight = REALM_SIZE + (lines.length - 1) * REALM_SIZE * REALM_LEADING;
        float block = nameHeight + EMBLEM_GAP + EMBLEM_SIZE;
        float reach = Math.min(room * 0.3f, 160);
        boolean found = false;
        for (int anchor = 0; anchor < count && !found; anchor++) {
            stage.screenToStageCoordinates(at.set(xs[anchor], ys[anchor]));
            for (int i = 0; i < NUDGES.length && !found; i += 2) {
                float tryX = at.x + NUDGES[i] * reach;
                float tryY = at.y - REALM_SIZE * 1.3f + NUDGES[i + 1] * reach * 0.6f;
                float x0 = tryX - width / 2;
                if (clear(kept, x0, tryY - block, x0 + width, tryY)
                      && clear(realms, x0 - REALM_SIZE, tryY - block - REALM_SIZE, x0 + width + REALM_SIZE,
                      tryY + REALM_SIZE)) {
                    middle = tryX;
                    top = tryY;
                    found = true;
                }
            }
        }
        if (!found) {
            return;
        }
        if (strength > 0.3f) {
            realms.addAll(middle - width / 2, top - nameHeight, middle + width / 2, top);
        }
        float tracking = REALM_SIZE * TRACKING;
        float baseline = top;
        for (String line : lines) {
            float left = middle - tracked(line) / 2;
            for (int i = 0; i < line.length(); i++) {
                layout.setText(realmFont, line, i, i + 1, tint, 0, Align.left, false, null);
                realmFont.draw(batch, layout, left, baseline);
                left += layout.width + tracking;
            }
            baseline -= REALM_SIZE * REALM_LEADING;
        }
        Texture emblem = year == 0 ? null : emblems.emblem(code, year);
        if (emblem != null) {
            float emblemTop = top - nameHeight - EMBLEM_GAP;
            float emblemLeft = middle - EMBLEM_SIZE / 2;
            if (strength > 0.3f) {
                realms.addAll(emblemLeft, emblemTop - EMBLEM_SIZE, emblemLeft + EMBLEM_SIZE, emblemTop);
            }
            tint.a = REALM_ALPHA * EMBLEM_ALPHA * strength;
            batch.setColor(tint);
            batch.draw(emblem, emblemLeft, emblemTop - EMBLEM_SIZE, EMBLEM_SIZE, EMBLEM_SIZE);
            batch.setColor(Color.WHITE);
        }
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

    /** How fully a name {@code width} wide shows over a territory with {@code room} to hold it, 0 to 1. */
    private static float fits(float room, float width) {
        return MathUtils.clamp((room - width * 0.6f) / (width * 0.5f), 0, 1);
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
