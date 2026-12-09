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

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Disposable;

/**
 * The shapes the new-campaign flow draws its own chrome from, on the GPU thread: flat rectangles, lines and corner
 * ticks, soft ramps that fade a picture into the panel under it, a soft spot of light, and smooth dots.
 */
final class SetupPaint implements Disposable {
    /** Texels across the disc textures; they are mipmapped, so dots a few units wide stay round. */
    private static final int DISC = 64;
    private static final int SPOT = 128;
    private static final int RAMP = 256;

    private final Texture white;
    private final Texture ramp;
    private final Texture spot;
    private final Texture disc;
    private final Texture ring;
    private final Texture hoop;
    private final Texture marker;
    private final Color tint = new Color();

    SetupPaint() {
        white = texture(solid(), false);
        ramp = texture(ramp(), false);
        spot = texture(spot(), false);
        disc = texture(disc(0), true);
        // An outline an eighth of the dot wide: one unit round an 8-unit dot
        ring = texture(disc(DISC / 8f), true);
        // About a unit wide drawn some 34 units across, for rings round stars
        hoop = texture(disc(2.4f), true);
        marker = texture(marker(), true);
    }

    /** A white triangle pointing down, its edges antialiased by sampling each texel four times four. */
    private static Pixmap marker() {
        Pixmap pixmap = new Pixmap(DISC, DISC, Pixmap.Format.RGBA8888);
        for (int y = 0; y < DISC; y++) {
            for (int x = 0; x < DISC; x++) {
                int inside = 0;
                for (int sy = 0; sy < 4; sy++) {
                    for (int sx = 0; sx < 4; sx++) {
                        float u = (x + (sx + 0.5f) / 4) / DISC;
                        float v = (y + (sy + 0.5f) / 4) / DISC;
                        if (Math.abs(u - 0.5f) <= 0.5f * (1 - v)) {
                            inside++;
                        }
                    }
                }
                pixmap.drawPixel(x, y, Color.rgba8888(1, 1, 1, inside / 16f));
            }
        }
        return pixmap;
    }

    private static Pixmap solid() {
        Pixmap pixmap = new Pixmap(4, 4, Pixmap.Format.RGBA8888);
        pixmap.setColor(Color.WHITE);
        pixmap.fill();
        return pixmap;
    }

    /** White, clear at the top and opaque at the bottom, easing in so the clear end fades out gently. */
    private static Pixmap ramp() {
        Pixmap pixmap = new Pixmap(1, RAMP, Pixmap.Format.RGBA8888);
        for (int y = 0; y < RAMP; y++) {
            pixmap.drawPixel(0, y, Color.rgba8888(1, 1, 1, (float) Math.pow(y / (RAMP - 1f), 1.3)));
        }
        return pixmap;
    }

    /** White, opaque in the middle and fading smoothly to clear at the edge. */
    private static Pixmap spot() {
        Pixmap pixmap = new Pixmap(SPOT, SPOT, Pixmap.Format.RGBA8888);
        float half = SPOT / 2f;
        for (int y = 0; y < SPOT; y++) {
            for (int x = 0; x < SPOT; x++) {
                float distance = (float) Math.hypot(x + 0.5f - half, y + 0.5f - half) / half;
                float fall = Math.max(0, 1 - distance);
                pixmap.drawPixel(x, y, Color.rgba8888(1, 1, 1, fall * fall * (3 - 2 * fall)));
            }
        }
        return pixmap;
    }

    /** A white dot, or a ring {@code width} texels wide when it is above 0, its edge antialiased. */
    private static Pixmap disc(float width) {
        Pixmap pixmap = new Pixmap(DISC, DISC, Pixmap.Format.RGBA8888);
        float radius = DISC / 2f - 1;
        float centre = DISC / 2f;
        for (int y = 0; y < DISC; y++) {
            for (int x = 0; x < DISC; x++) {
                float distance = (float) Math.hypot(x + 0.5f - centre, y + 0.5f - centre);
                float outer = clamp(radius - distance + 0.5f);
                float alpha = width <= 0 ? outer : Math.min(outer, clamp(distance - (radius - width) + 0.5f));
                pixmap.drawPixel(x, y, Color.rgba8888(1, 1, 1, alpha));
            }
        }
        return pixmap;
    }

    private static float clamp(float value) {
        return Math.max(0, Math.min(1, value));
    }

    private static Texture texture(Pixmap pixmap, boolean mipmapped) {
        Texture texture = new Texture(pixmap, mipmapped);
        texture.setFilter(mipmapped ? Texture.TextureFilter.MipMapLinearLinear : Texture.TextureFilter.Linear,
              Texture.TextureFilter.Linear);
        pixmap.dispose();
        return texture;
    }

    private void color(Batch batch, Color color, float alpha) {
        batch.setColor(tint.set(color.r, color.g, color.b, color.a * alpha));
    }

    /** A rectangle of {@code color} at {@code alpha}. */
    void rect(Batch batch, Color color, float alpha, float x, float y, float width, float height) {
        color(batch, color, alpha);
        batch.draw(white, x, y, width, height);
        batch.setColor(Color.WHITE);
    }

    /** The outline of a rectangle, {@code weight} wide inside it. */
    void frame(Batch batch, Color color, float alpha, float x, float y, float width, float height, float weight) {
        rect(batch, color, alpha, x, y, width, weight);
        rect(batch, color, alpha, x, y + height - weight, width, weight);
        rect(batch, color, alpha, x, y + weight, weight, height - 2 * weight);
        rect(batch, color, alpha, x + width - weight, y + weight, weight, height - 2 * weight);
    }

    /** Corner ticks {@code length} long and {@code weight} wide at the four corners of a rectangle, inside it. */
    void ticks(Batch batch, Color color, float alpha, float x, float y, float width, float height, float length,
          float weight) {
        float right = x + width;
        float top = y + height;
        rect(batch, color, alpha, x, y, length, weight);
        rect(batch, color, alpha, x, y, weight, length);
        rect(batch, color, alpha, right - length, y, length, weight);
        rect(batch, color, alpha, right - weight, y, weight, length);
        rect(batch, color, alpha, x, top - weight, length, weight);
        rect(batch, color, alpha, x, top - length, weight, length);
        rect(batch, color, alpha, right - length, top - weight, length, weight);
        rect(batch, color, alpha, right - weight, top - length, weight, length);
    }

    /**
     * {@code color} fading in over a rectangle, clear at its top edge and at {@code alpha} at its bottom, or the other
     * way up when {@code downward} is false.
     */
    void fade(Batch batch, Color color, float alpha, float x, float y, float width, float height, boolean downward) {
        color(batch, color, alpha);
        if (downward) {
            batch.draw(ramp, x, y, width, height, 0, 1, 1, 0);
        } else {
            batch.draw(ramp, x, y, width, height, 0, 0, 1, 1);
        }
        batch.setColor(Color.WHITE);
    }

    /** A soft spot of {@code color} filling the ellipse in a rectangle, at {@code alpha} in its middle. */
    void spot(Batch batch, Color color, float alpha, float x, float y, float width, float height) {
        color(batch, color, alpha);
        batch.draw(spot, x, y, width, height);
        batch.setColor(Color.WHITE);
    }

    /** A dot {@code size} across centred on ({@code x}, {@code y}), filled or as a ring. */
    void dot(Batch batch, Color color, float alpha, float x, float y, float size, boolean filled) {
        color(batch, color, alpha);
        batch.draw(filled ? disc : ring, x - size / 2, y - size / 2, size, size);
        batch.setColor(Color.WHITE);
    }

    /** A triangle pointing down, {@code width} wide and {@code height} high, its point at ({@code x}, {@code y}). */
    void marker(Batch batch, Color color, float alpha, float x, float y, float width, float height) {
        color(batch, color, alpha);
        batch.draw(marker, x - width / 2, y, width, height);
        batch.setColor(Color.WHITE);
    }

    /** A thin ring filling the ellipse in a rectangle, as a star seen at a tilt is ringed. */
    void hoop(Batch batch, Color color, float alpha, float x, float y, float width, float height) {
        color(batch, color, alpha);
        batch.draw(hoop, x, y, width, height);
        batch.setColor(Color.WHITE);
    }

    /**
     * A triangle {@code size} across centred on ({@code x}, {@code y}), pointing {@code degrees} anticlockwise from
     * the right.
     */
    void arrow(Batch batch, Color color, float alpha, float x, float y, float size, float degrees) {
        color(batch, color, alpha);
        batch.draw(marker, x - size / 2, y - size / 2, size / 2, size / 2, size, size, 1, 1, degrees + 90, 0, 0,
              marker.getWidth(), marker.getHeight(), false, false);
        batch.setColor(Color.WHITE);
    }

    /**
     * A line {@code weight} wide from ({@code x1}, {@code y1}) to ({@code x2}, {@code y2}), broken into dashes
     * {@code dash} long with {@code gap} between them, the first starting {@code phase} along; solid when {@code gap}
     * is 0.
     */
    void dashes(Batch batch, Color color, float alpha, float x1, float y1, float x2, float y2, float weight, float dash,
          float gap, float phase) {
        float length = Vector2.dst(x1, y1, x2, y2);
        if (length < 0.5f) {
            return;
        }
        float degrees = MathUtils.atan2Deg360(y2 - y1, x2 - x1);
        float cos = (x2 - x1) / length;
        float sin = (y2 - y1) / length;
        float period = gap <= 0 ? length : dash + gap;
        color(batch, color, alpha);
        for (float at = gap <= 0 ? 0 : phase % period - period; at < length; at += period) {
            float from = Math.max(0, at);
            float to = Math.min(length, gap <= 0 ? length : at + dash);
            if (to > from) {
                batch.draw(white, x1 + cos * from, y1 + sin * from - weight / 2, 0, weight / 2, to - from, weight, 1,
                      1, degrees, 0, 0, 1, 1, false, false);
            }
        }
        batch.setColor(Color.WHITE);
    }

    /** {@code texture} at {@code alpha}, tinted {@code color}, in a rectangle. */
    void image(Batch batch, Texture texture, Color color, float alpha, float x, float y, float width, float height) {
        color(batch, color, alpha);
        batch.draw(texture, x, y, width, height);
        batch.setColor(Color.WHITE);
    }

    /**
     * {@code texture} at {@code alpha} filling a rectangle, cut evenly at its sides or top and bottom where its shape
     * differs from the rectangle's.
     */
    void cover(Batch batch, Texture texture, float alpha, float x, float y, float width, float height) {
        float shown = width / height;
        float own = texture.getWidth() / (float) texture.getHeight();
        float u = 0;
        float v = 0;
        if (own > shown) {
            u = (1 - shown / own) / 2;
        } else {
            v = (1 - own / shown) / 2;
        }
        color(batch, Color.WHITE, alpha);
        batch.draw(texture, x, y, width, height, u, 1 - v, 1 - u, v);
        batch.setColor(Color.WHITE);
    }

    @Override
    public void dispose() {
        marker.dispose();
        white.dispose();
        ramp.dispose();
        spot.dispose();
        disc.dispose();
        ring.dispose();
        hoop.dispose();
    }
}
