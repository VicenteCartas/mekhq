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

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix3;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Disposable;
import jakarta.annotation.Nullable;
import megamek.client.ui.gdx.UiTheme;
import megamek.common.Configuration;
import megamek.logging.MMLogger;

/**
 * A new campaign's planetfall, from its home world's star on the new-campaign screen's map down into the command post.
 * The star swells into a flare that resolves into the world, seen whole from far out; the camera closes on it to a
 * high orbit, where the company's DropShip slides past it and burns for the descent. The camera cuts to the ship's
 * flank as it falls heat shield first through the atmosphere, its shield glowing and a sheath of plasma streaming off
 * it; then to the ground of the landing zone, where it burns down out of the sky, its hex grid locking onto the ground
 * and dust rolling out from under the ship as it sets down; then the command post shows from under it all.
 *
 * <p>The world is drawn whole in one pass, ray traced from the camera: warped continents and seas coloured by its
 * water and temperature, relief lit by the sun, clouds with their shadows, an atmosphere scattering its light, city
 * lights on its night side, its detail following the camera from orbit down to the ground. Its space is the landing
 * zone's, in kilometres: x east, y up, the world's centre a radius under the origin. The DropShip is drawn in its own
 * space, in metres round the camera, so neither loses precision; its plasma, plume and dust are ray marched over it.</p>
 *
 * <p>The fall plays through while the campaign is built; once the ship is {@link #down down}, its scene fades off what
 * is under it, for the campaign to open there.</p>
 */
final class Planetfall implements Disposable {
    private static final MMLogger LOGGER = MMLogger.create(Planetfall.class);

    /** What the world looks like: its name, radius in km, water in percent, mean temperature and whether it's lit. */
    record Ground(String name, float radius, float water, float temperature, boolean lit, long seed) { }

    static final Path SHIP = Path.of("data", "models", "hq", "dropship.glb");
    /** The DropShip's breadth in metres, whatever units its model was built in. */
    private static final float SHIP_BREADTH = 66;

    /** The cuts: to the ship falling through the atmosphere, then to the ground it lands on. */
    private static final float ENTRY = 10.3f;
    private static final float ZONE = ENTRY + 12.2f;
    /** When the ship sets down, when the command post starts to show, and when the fall is over. */
    private static final float TOUCHDOWN = ZONE + 6.5f;
    private static final float REVEAL = TOUCHDOWN + 1;
    private static final float END = REVEAL + 1;
    /**
     * In orbit the ship closes on the world nose first on a low burn, then turns over, heat shield to the world, before
     * the entry: when the turn starts and how long it takes.
     */
    private static final float TURN = 5.0f;
    private static final float TURN_TAKES = 4.5f;
    /** When the legs swing down out of the hull on the way down to the zone, and how long they take. */
    private static final float GEAR = ZONE + 1.8f;
    /** How long before the landing cut the engines light, the ship upright out of the cloud. */
    private static final float IGNITION = 1.7f;
    /** How long the entry holds on the ship upright, its engines burning, before the cut to the landing. */
    private static final float HOLD = 0.5f;
    /** When the crew are told to brace, the ship low over the zone. */
    private static final float BRACE = TOUCHDOWN - 2.6f;
    private static final float GEAR_TAKES = 1.3f;
    /** How the ship turns about its axis: at what angle in orbit, how fast on the way down, how long it takes to stop. */
    private static final float ORBIT_ROLL = 20;
    private static final float ROLL_RATE = 3;
    private static final float ROLL_SETTLES = 1.5f;
    /**
     * The six engine bells under the ship, in the model's units: their axes stand round its own this far out, at every
     * sixth of a turn from a twelfth, their mouths this wide and this low.
     */
    private static final float BELL_RING = 0.325f;
    private static final float BELL_MOUTH = 0.115f;
    private static final float BELL_LOW = -0.682f;
    private static final float FIELD_OF_VIEW = 40;
    /** The cloud deck's height in km, as the world draws it, and the top and the base the entry falls through. */
    private static final float CLOUDS = 8;
    private static final float CLOUD_TOP = 9.6f;
    private static final float CLOUD_BASE = 6.2f;
    /** How fast the cloud streams across the picture as the ship falls through it, in half screen heights a second. */
    private static final float FLOW = 1.6f;

    /** The orbit shot's camera: clock, degrees from the landing zone, log altitude in km and pitch below level. */
    private static final float[] KEY_TIME = { 0, 0.9f, 1.8f, 4.6f, 8.5f, ENTRY + 0.4f };
    private static final float[] KEY_ARC = { 30, 27, 22, 18, 15.5f, 14 };
    private static final float[] KEY_HIGH = logs(26000, 16000, 5000, 1300, 480, 330);
    private static final float[] KEY_PITCH = { 90, 86, 66, 40, 27, 25 };
    /**
     * The ship's way past that camera, in metres to its right, above it and ahead of it: in a straight line from over
     * and behind it, out ahead and down toward the world, nose first, coasting once the burn is cut; how far along it
     * the ship is at each time.
     */
    private static final Vector3 SHIP_FROM = new Vector3(40, 90, -30);
    private static final Vector3 SHIP_TO = new Vector3(6, -25, 215);
    private static final float[] SHIP_TIME = { 1.6f, 3.4f, TURN, 8.5f, ENTRY + 0.4f };
    private static final float[] SHIP_ALONG = { 0, 0.66f, 0.9f, 0.975f, 1 };
    /**
     * The entry: the ship's log altitude and its range to the landing zone, in km. Keys past either cut keep it moving
     * through them.
     */
    private static final float[] ENTRY_TIME = { ENTRY - 1.2f, ENTRY, ENTRY + 1.2f, ENTRY + 2.6f, ENTRY + 4,
                                                    ENTRY + 5.2f, ENTRY + 6.3f, ENTRY + 7.5f, ENTRY + 8.6f, ZONE - HOLD,
                                                    ZONE, ZONE + 1.1f };
    private static final float[] ENTRY_HIGH = logs(150, 120, 95, 68, 40, 20, 11.2f, 8.4f, 6.0f, 4.1f, 3.8f, 3.2f);
    private static final float[] ENTRY_RANGE = { 250, 200, 160, 118, 80, 52, 40, 35, 31, 28, 27.4f, 26.2f };
    /** The landing: the height of the ship's feet over the ground, and its place east and south of the zone, in km. */
    private static final float[] LAND_TIME = { ZONE - 1.3f, ZONE, ZONE + 1.5f, ZONE + 3.0f, ZONE + 4.4f, ZONE + 5.5f,
                                               TOUCHDOWN };
    private static final float[] LAND_HIGH = { 2.7f, 1.7f, 0.8f, 0.3f, 0.08f, 0.012f, 0 };
    private static final float[] LAND_EAST = { 0.95f, 0.62f, 0.28f, 0.08f, 0.015f, 0.002f, 0 };
    private static final float[] LAND_SOUTH = { -1.3f, -0.85f, -0.4f, -0.12f, -0.02f, -0.003f, 0 };
    /** Where the landing is watched from, in km east, up and south of the zone. */
    private static final Vector3 WATCHER = new Vector3(-0.25f, 0.03f, 0.4f);

    private static final Vector3 SUN = new Vector3(-0.8f, 0.45f, -0.4f).nor();

    /** The cells gradient noise repeats over, along each axis, and the texels its table gives each cell. */
    private static final int NOISE_CELLS = 16;
    private static final int NOISE_TEXELS = 8;
    /** The texture unit the noise table is bound to while the shaders that read it draw. */
    private static final int NOISE_UNIT = 4;
    /** The texels along each side of each of the cloud deck's baked levels, the levels, and the unit they're bound to. */
    private static final int CLOUD_TEXELS = 2048;
    private static final int CLOUD_LAYERS = 3;
    private static final int CLOUD_UNIT = 5;

    private static final String HASH = """
          float hash(vec3 p) {
              p = fract(p * 0.1031);
              p += dot(p, p.zyx + 31.32);
              return fract((p.x + p.y) * p.z);
          }
          """;

    /** Gradient noise worked out from its lattice, which wraps round every few cells as its table does. */
    private static final String LATTICE = """
          vec3 hash3(vec3 p) {
              p = fract(p * vec3(0.1031, 0.1030, 0.0973));
              p += dot(p, p.yxz + 33.33);
              return fract((p.xxy + p.yxx) * p.zyx) * 2.0 - 1.0;
          }

          float corner(vec3 i, vec3 f, vec3 o) {
              return dot(hash3(mod(i + o, %d.0)), f - o);
          }

          float lattice(vec3 x) {
              vec3 i = floor(x);
              vec3 f = fract(x);
              vec3 u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
              return mix(mix(mix(corner(i, f, vec3(0, 0, 0)), corner(i, f, vec3(1, 0, 0)), u.x),
                             mix(corner(i, f, vec3(0, 1, 0)), corner(i, f, vec3(1, 1, 0)), u.x), u.y),
                         mix(mix(corner(i, f, vec3(0, 0, 1)), corner(i, f, vec3(1, 0, 1)), u.x),
                             mix(corner(i, f, vec3(0, 1, 1)), corner(i, f, vec3(1, 1, 1)), u.x), u.y), u.z);
          }
          """.formatted(NOISE_CELLS);

    /**
     * Hashes and gradient noise, shared by the shaders that need them. The noise is read from a table worked out once,
     * {@link #BAKE_FRAGMENT}, as working it out afresh for each of the hundred and more reads a pixel of the world makes
     * costs several times as much.
     */
    private static final String NOISE = HASH + LATTICE + """
          uniform sampler3D u_noise;

          // Gradient noise: smooth, without the square cells value noise shows, about 0 and within about 1 of it
          float gradient(vec3 x) {
              return texture(u_noise, x * (1.0 / %d.0)).r;
          }

          // The same, worked out afresh where its cells span so many pixels that the table's steps between texels, a
          // 256th of one apart, would show: in light falling on relief, which turns on how the height changes
          // pixel to pixel
          float gradient(vec3 x, float cellPixels) {
              return cellPixels > %d.0 ? lattice(x) : gradient(x);
          }

          float noise(vec3 x) {
              return clamp(0.5 + 0.9 * gradient(x), 0.0, 1.0);
          }
          """.formatted(NOISE_CELLS, 32 * NOISE_TEXELS);

    /** Works out one layer of the noise table: gradient noise over a lattice that wraps round every few cells. */
    private static final String BAKE_FRAGMENT = """
          #version 330 core
          uniform float u_layer;
          out vec4 fragColor;
          """ + LATTICE + """

          void main() {
              fragColor = vec4(lattice(vec3(gl_FragCoord.xy, u_layer + 0.5) / %d.0), 0.0, 0.0, 1.0);
          }
          """.formatted(NOISE_TEXELS);

    /** Hot gas and metal by temperature, 0 to 1: dull red, orange, yellow, then near white. */
    private static final String FIRE = """
          vec3 fire(float t) {
              return vec3(1.0, 0.24, 0.05) * smoothstep(0.0, 0.4, t) + vec3(0.0, 0.46, 0.2) * smoothstep(0.35, 0.75, t)
                    + vec3(0.0, 0.25, 0.55) * smoothstep(0.7, 1.0, t);
          }
          """;

    private static final String SCREEN_VERTEX = """
          #version 330 core
          in vec3 a_position;
          out vec2 v_device;
          void main() {
              v_device = a_position.xy;
              gl_Position = vec4(a_position.xy, 0.0, 1.0);
          }
          """;

    /** The world shader's inputs and the noise the world and its cloud deck are worked out from. */
    private static final String WORLD_HEAD = """
          #version 330 core
          in vec2 v_device;
          uniform vec3 u_eye;
          uniform vec3 u_right;
          uniform vec3 u_up;
          uniform vec3 u_ahead;
          uniform vec2 u_lens;
          uniform float u_pixel;
          uniform float u_high;
          uniform float u_radius;
          uniform vec3 u_sun;
          uniform vec3 u_seed;
          uniform float u_water;
          uniform float u_heat;
          uniform float u_lit;
          uniform float u_time;
          uniform float u_alpha;
          uniform float u_fog;
          uniform vec2 u_drift;
          uniform float u_grid;
          uniform float u_front;
          uniform float u_ring;
          uniform vec3 u_flame;
          uniform float u_flamePower;
          uniform vec3 u_shadow;
          uniform float u_shadowSize;
          // 1 while the deck is baked, every octave worked out even where it's clear, so its mipmaps average true
          uniform float u_baking;
          out vec4 fragColor;
          """ + NOISE + """

          const float CLOUDS = 8.0;
          // How far out along the way in, in km from the landing zone, the front the ship falls through begins
          const float FRONT_FROM = 25.0;
          const float SCALE_HEIGHT = 8.0;
          // How steep the relief's light falls, in km of rise for each unit of height
          const float RELIEF = 60.0;
          const mat3 TURN = mat3(0.00, 0.80, 0.60, -0.80, 0.36, -0.48, -0.60, -0.48, 0.64);
          const vec3 SKY = vec3(0.28, 0.52, 1.0);
          const vec3 HAZE = vec3(0.7, 0.79, 0.92);
          const vec3 GREEN = vec3(0.22, 1.0, 0.5);
          const vec3 AMBER = vec3(1.0, 0.72, 0.3);

          // Noise in octaves from waves of big km down to those a pixel of foot km still shows, the rest at their mean;
          // for relief, worked out exactly where the table's steps would show in its light, the more readily the more
          // sharply it is lit
          float fbm(vec3 km, float big, float foot, int most, vec3 seed, float sharp) {
              // The seed shifts each octave rather than scaling with it, which would lose float precision
              vec3 q = km / big;
              float sum = 0.0;
              float amp = 0.5;
              float wave = big;
              float total = 1.0 - pow(0.5, float(most));
              float used = 0.0;
              for (int i = 0; i < 24; i++) {
                  if (i >= most) {
                      break;
                  }
                  float shown = smoothstep(foot * 0.9, foot * 2.2, wave);
                  if (shown <= 0.0) {
                      break;
                  }
                  float g = sharp > 0.0 ? gradient(q + seed, wave / foot * sharp) : gradient(q + seed);
                  sum += amp * mix(0.5, clamp(0.5 + 0.9 * g, 0.0, 1.0), shown);
                  used += amp;
                  amp *= 0.5;
                  wave *= 0.5;
                  q = TURN * q * 2.0;
              }
              return (sum + 0.5 * (total - used)) / total;
          }

          float fbm(vec3 km, float big, float foot, int most, vec3 seed) {
              return fbm(km, big, foot, most, seed, 0.0);
          }

          float relief(vec3 km, float big, float foot, int most, vec3 seed) {
              return fbm(km, big, foot, most, seed, 1.0);
          }

          // Mountain crests: sharp where the noise crosses its mean, each octave strongest on the crests of the last
          float ridges(vec3 km, float big, float foot, int most, vec3 seed) {
              vec3 q = km / big;
              float sum = 0.0;
              float amp = 0.5;
              float wave = big;
              float weight = 1.0;
              for (int i = 0; i < 12; i++) {
                  if (i >= most) {
                      break;
                  }
                  float shown = smoothstep(foot * 0.9, foot * 2.2, wave);
                  if (shown <= 0.0) {
                      break;
                  }
                  float crest = 1.0 - abs(gradient(q + seed, wave / foot) * 1.6);
                  crest *= crest * weight;
                  weight = clamp(crest * 1.6, 0.0, 1.0);
                  sum += amp * crest * shown;
                  amp *= 0.5;
                  wave *= 0.5;
                  q = TURN * q * 2.0;
              }
              return sum;
          }

          float seaLevel() {
              return mix(0.386, 0.65, u_water);
          }

          // Where the continents' noise is read for a point: swirled, so coasts curl rather than blot
          vec3 warped(vec3 at, float foot) {
              vec3 swirl = vec3(relief(at, 2400.0, foot, 4, u_seed + 11.0), relief(at, 2400.0, foot, 4, u_seed + 23.0),
                    relief(at, 2400.0, foot, 4, u_seed + 37.0)) - 0.5;
              return at + swirl * 1100.0;
          }

          // The height at at, p being where its noise is read
          float height(vec3 p, vec3 at, float foot) {
              float h = relief(p, 3200.0, foot, 22, u_seed);
              float sea = seaLevel();
              float inland = smoothstep(sea + 0.01, sea + 0.12, h);
              float range = smoothstep(0.35, 0.7, relief(p, 1500.0, foot, 3, u_seed.zxy + 51.0));
              h += inland * range * ridges(p, 420.0, foot, 9, u_seed.yzx + 7.0) * 0.16;
              // The landing zone stands on a continent: sea within a few thousand km of it is raised to lowland, the
              // coast traced by the noise
              float coast = relief(p, 900.0, foot, 4, u_seed.zyx + 13.0) - 0.5;
              float continent = 1.0 - smoothstep(2200.0, 3400.0, length(at) + coast * 2400.0);
              float lowland = sea + 0.012 + 0.05 * smoothstep(-0.3, 0.02, h - sea);
              h = mix(h, max(h, lowland), continent);
              // and on low plains a little above the sea
              return mix(h, sea + 0.04 + (h - 0.5) * 0.12, exp(-dot(at, at) / (250.0 * 250.0)));
          }

          // How much more sharply the light on the cloud tops turns on their noise than the light on the ground does
          const float BILLOWED = 8.0;
          // Sharp enough that noise is always worked out exactly
          const float EXACT = 1e6;

          // The deck's noise, as fbm over 1000 km, given up as clear once the octaves left could not lift it to cover
          float deck(vec3 km, float foot, float cover) {
              vec3 q = km / 1000.0;
              vec3 seed = u_seed.yzx + 5.0;
              float sum = 0.0;
              float amp = 0.5;
              float wave = 1000.0;
              float total = 1.0 - pow(0.5, 12.0);
              float used = 0.0;
              for (int i = 0; i < 12; i++) {
                  float shown = smoothstep(foot * 0.9, foot * 2.2, wave);
                  if (shown <= 0.0) {
                      break;
                  }
                  sum += amp * mix(0.5, clamp(0.5 + 0.9 * gradient(q + seed, wave / foot * BILLOWED), 0.0, 1.0), shown);
                  used += amp;
                  // The octaves left seldom all peak together, so most of their reach is enough
                  if (sum + (total - used) * 0.6 < cover * total) {
                      return 0.0;
                  }
                  amp *= 0.5;
                  wave *= 0.5;
                  q = TURN * q * 2.0;
              }
              return (sum + 0.5 * (total - used)) / total;
          }

          // The cloud deck at p, worked out afresh: x its cover, 0 to 1, y how far it stands over its edge. The swirl
          // moves the deck by hundreds of km: where its slope is worked out from it, swirled is EXACT, as the table's
          // steps would tear it.
          vec2 deckAt(vec3 p, float foot, float swirled) {
              vec3 q = p;
              vec3 swirl = vec3(fbm(q, 1300.0, foot, 3, u_seed.yzx + 71.0, swirled),
                    fbm(q, 1300.0, foot, 3, u_seed.zxy + 83.0, swirled), 0.5) - 0.5;
              // A bank of cloud lies over the way in, from just short of the landing zone a hundred or so km out, ragged
              // along its edges; the ship falls through it, out under its edge into open sky, the zone itself clear
              float across = (p.x + swirl.x * 120.0) / 60.0;
              float front = exp(-across * across) * smoothstep(FRONT_FROM, FRONT_FROM + 10.0, p.z)
                    * (1.0 - smoothstep(90.0, 160.0, p.z + swirl.y * 80.0));
              // and the sky is overcast over the two thousand km and more of the way in, broken here and there
              float overcast = 1.0 - smoothstep(1100.0, 1900.0, length(p.xz - vec2(0.0, 800.0)) + swirl.x * 600.0);
              // thickest along the ship's way down from orbit, a few hundred km either side of it
              float lane = exp(-pow((p.x + swirl.x * 400.0) / 380.0, 2.0)) * smoothstep(60.0, 220.0, p.z)
                    * (1.0 - smoothstep(1700.0, 2600.0, p.z + swirl.y * 700.0));
              float breaks = smoothstep(0.45, 0.75, fbm(q, 250.0, foot, 4, u_seed.yxz + 61.0)) * (1.0 - front)
                    * (1.0 - 0.75 * lane);
              // but for a clearing round the zone, reaching out north of it, away from the way in: thinning gently
              // enough that the deck's own heaps and billows fray its edge
              vec2 warp = vec2(fbm(q, 25.0, foot, 4, u_seed.xzy + 47.0), fbm(q, 25.0, foot, 4, u_seed.zyx + 53.0));
              vec2 off = (p.xz - vec2(0.0, -35.0) + (warp - 0.5) * 70.0) / 60.0;
              float clear = exp(-dot(off, off));
              float cover = mix(0.55, 0.5, u_water) - (0.24 - 0.26 * breaks) * overcast - 0.08 * lane - 0.12 * front
                    + 0.6 * clear;
              // Drawn out along the wind into bands and streaks
              vec3 drawn = q + swirl * 900.0;
              drawn.x *= 0.45;
              float c = deck(drawn, foot, cover - 0.08 - u_baking);
              // Billows tens of km across lump the deck and fray its edges
              if (c > cover - 0.08 - u_baking) {
                  c += (fbm(q, 60.0, foot, 6, u_seed.zyx + 29.0, BILLOWED) - 0.5) * 0.16;
              }
              return vec2(smoothstep(cover - 0.01, cover + 0.13, c), c - cover);
          }

          """;

    /**
     * The squares the cloud deck is baked over, coarse to fine, each one's centre in km east and south of the zone and
     * its side: the zone's side of the world, the way in, and the last few hundred km of it, where the entry flies.
     */
    private static final String CLOUD_LEVELS = """
          const float CLOUD_TEXELS = %d.0;
          const vec3 LEVELS[%d] = vec3[](vec3(0.0, 0.0, 8192.0), vec3(0.0, 500.0, 2048.0), vec3(0.0, 110.0, 288.0));
          """.formatted(CLOUD_TEXELS, CLOUD_LAYERS);

    /**
     * Bakes one level of the cloud deck, laid flat over the world: its cover and how far it stands over its edge,
     * worked out once so the world reads it rather than working out a dozen octaves of noise thrice a pixel.
     */
    private static final String CLOUD_BAKE_FRAGMENT = WORLD_HEAD + CLOUD_LEVELS + """
          uniform float u_layer;

          void main() {
              vec3 level = LEVELS[int(u_layer)];
              vec2 xz = level.xy + (gl_FragCoord.xy / CLOUD_TEXELS - 0.5) * level.z;
              float rc = u_radius + CLOUDS;
              vec3 p = vec3(xz.x, sqrt(max(rc * rc - dot(xz, xz), 0.0)) - u_radius, xz.y);
              fragColor = vec4(deckAt(p, level.z / CLOUD_TEXELS, EXACT), 0.0, 1.0);
          }
          """;

    /** The world and the sky round it, ray traced from the camera. */
    private static final String WORLD_FRAGMENT = WORLD_HEAD + CLOUD_LEVELS + """
          uniform sampler2DArray u_clouds;

          float heaped(float thick) {
              return clamp(thick, -0.02, 0.6) * 22.0;
          }

          // The cloud deck at p read from its bake, its cover averaged over the pixel so it fades out from afar as
          // it breaks up rather than ending sharp: x its cover, y how far it stands over its edge, zw how its heaps'
          // rise in km changes for each km east and south, if sloped. covered is how much of it the bake gives; the
          // rest is for the caller to work out afresh.
          vec4 baked(vec3 p, float foot, bool sloped, out float covered) {
              vec4 deck = vec4(0.0);
              covered = 0.0;
              for (int i = 0; i < LEVELS.length(); i++) {
                  vec3 level = LEVELS[i];
                  vec2 uv = (p.xz - level.xy) / level.z + 0.5;
                  float w = 1.0 - smoothstep(0.46, 0.495, max(abs(uv.x - 0.5), abs(uv.y - 0.5)));
                  if (w <= 0.0) {
                      continue;
                  }
                  float lod = max(log2(foot * CLOUD_TEXELS / level.z), 0.0);
                  vec2 read = textureLod(u_clouds, vec3(uv, i), lod).rg;
                  vec2 slope = vec2(0.0);
                  if (sloped) {
                      // Across a texel either way at the detail read, wide enough for the filter's steps not to show
                      float across = exp2(lod) / CLOUD_TEXELS;
                      slope = vec2(heaped(textureLod(u_clouds, vec3(uv + vec2(across, 0.0), i), lod).g)
                                  - heaped(textureLod(u_clouds, vec3(uv - vec2(across, 0.0), i), lod).g),
                                  heaped(textureLod(u_clouds, vec3(uv + vec2(0.0, across), i), lod).g)
                                  - heaped(textureLod(u_clouds, vec3(uv - vec2(0.0, across), i), lod).g))
                            / (2.0 * across * level.z);
                  }
                  deck = mix(deck, vec4(read, slope), w);
                  covered = max(covered, w);
              }
              // The bake lies flat over the zone's side of the world: far round it, the deck is worked out afresh
              float kept = step(-u_radius, p.y) * (1.0 - smoothstep(0.6, 0.7, length(p.xz) / u_radius));
              covered *= kept;
              return deck * kept;
          }

          vec2 deckAt(vec3 p, float foot) {
              float covered;
              vec2 deck = baked(p, foot, false, covered).xy;
              if (covered < 1.0) {
                  deck += (1.0 - covered) * deckAt(p, foot, 0.0);
              }
              return deck;
          }

          float cloud(vec3 p, float foot) {
              return deckAt(p, foot).x;
          }

          vec2 hexAt(vec2 p, float size) {
              p /= size;
              vec3 cube = vec3(2.0 / 3.0 * p.x, -1.0 / 3.0 * p.x + 0.57735027 * p.y, 0.0);
              cube.z = -cube.x - cube.y;
              vec3 rounded = floor(cube + 0.5);
              vec3 off = abs(rounded - cube);
              if (off.x > off.y && off.x > off.z) {
                  rounded.x = -rounded.y - rounded.z;
              } else if (off.y > off.z) {
                  rounded.y = -rounded.x - rounded.z;
              }
              return vec2(rounded.x, rounded.y + (rounded.x - mod(rounded.x, 2.0)) / 2.0);
          }

          // The landing zone's hex grid locking in from it outward, and its ring; p in metres from it
          vec3 grid(vec2 p) {
              float size = 30.0;
              vec2 at = hexAt(p, size);
              vec2 centre = size * vec2(1.5 * at.x, 1.7320508 * (at.y + mod(at.x, 2.0) * 0.5));
              vec2 local = (p - centre) / size;
              float d = max(abs(local.y), max(abs(dot(local, vec2(0.8660254, 0.5))),
                    abs(dot(local, vec2(0.8660254, -0.5)))));
              float w = max(length(fwidth(p)) / size * 0.75, 1e-5);
              // Lines closer than a few pixels apart, far off along the ground, fade rather than shimmer
              float line = (1.0 - smoothstep(0.4 * w, 1.4 * w, 0.8660254 - d)) * (1.0 - smoothstep(0.25, 0.6, w));
              float away = length(p);
              float locked = 1.0 - smoothstep(u_front - 40.0, u_front, away);
              float front = exp(-pow((away - u_front) / 30.0, 2.0));
              float edge = 1.0 - smoothstep(520.0, 760.0, away);
              vec3 colour = GREEN * (line * (0.16 * locked + 0.8 * front) + front * 0.03) * edge * u_grid;
              float pulse = fract(u_time * 0.6);
              float ring = exp(-pow((away - 66.0) / max(w * size, 1.2), 2.0))
                    + 0.6 * (1.0 - pulse) * exp(-pow((away - 66.0 * (1.0 + pulse * 1.6)) / max(w * size, 1.5), 2.0));
              return colour + AMBER * ring * u_ring;
          }

          // The normal n leaned by how rise, in km, changes to the next pixel over, at the point at
          vec3 tilted(vec3 at, vec3 n, float rise) {
              vec3 stepX = dFdx(at);
              vec3 stepY = dFdy(at);
              vec3 sideX = cross(stepY, n);
              vec3 sideY = cross(n, stepX);
              float spread = dot(stepX, sideX);
              if (abs(spread) < 1e-14) {
                  return n;
              }
              vec3 slope = sign(spread) * (dFdx(rise) * sideX + dFdy(rise) * sideY) / abs(spread);
              return normalize(n - slope * min(1.0, 2.0 / max(length(slope), 1e-6)));
          }

          vec3 ground(vec3 at, vec3 n, vec3 ray, float foot) {
              vec3 p = warped(at, foot);
              float h = height(p, at, foot);
              float sea = seaLevel();
              vec3 climate = normalize(vec3(0.0, 0.5, 0.8660254));
              float lat = asin(clamp(dot(n, climate), -1.0, 1.0));
              float wet = fbm(at, 1800.0, foot, 6, u_seed.zxy + 17.0);
              float above = max(h - sea, 0.0);
              float warmth = u_heat + 15.0 - 52.0 * lat * lat - above * 140.0;
              vec3 colour;
              float water = step(h, sea);
              if (water > 0.5) {
                  float deep = smoothstep(0.0, 0.08, sea - h);
                  colour = mix(vec3(0.03, 0.13, 0.17), vec3(0.008, 0.03, 0.07), deep);
                  colour = mix(colour, vec3(0.75, 0.8, 0.85), smoothstep(-6.0, -14.0, warmth));
              } else {
                  vec3 forest = vec3(0.04, 0.08, 0.03);
                  vec3 scrub = vec3(0.24, 0.2, 0.1);
                  vec3 sand = vec3(0.42, 0.32, 0.19);
                  vec3 tundra = vec3(0.2, 0.19, 0.16);
                  vec3 rock = vec3(0.16, 0.14, 0.12);
                  vec3 snow = vec3(0.8, 0.83, 0.88);
                  // Woods, meadows and scrub in patches a few km across, seen once the world is near
                  float cover = fbm(at, 9.0, foot, 14, u_seed.yxz + 41.0) - 0.5;
                  float meadow = fbm(at, 1.6, foot, 10, u_seed.zyx + 63.0) - 0.5;
                  // The landing zone is a clearing in whatever woods stand round it
                  float clearing = smoothstep(0.22, 0.55, length(at.xz) + (cover + meadow) * 0.25);
                  // Woods gather in tracts tens of km across, and seen from far off blend into the green rather than
                  // speckle it
                  float tracts = fbm(at, 60.0, foot, 4, u_seed.xzy + 47.0) - 0.5;
                  float woods = smoothstep(-0.02, 0.1, cover + tracts * 0.7 + (wet - 0.5) * 0.6) * clearing;
                  woods = mix(woods, 0.4 * clearing, smoothstep(0.08, 1.5, foot));
                  float canopy = 0.75 + 0.5 * noise(at / max(0.018, foot * 2.0) + u_seed);
                  vec3 field = mix(vec3(0.17, 0.23, 0.08), vec3(0.3, 0.27, 0.12), smoothstep(-0.06, 0.14, meadow));
                  vec3 green = mix(field, forest * canopy, woods);
                  vec3 dry = mix(scrub, sand, smoothstep(0.45, 0.3, wet + cover * 0.4));
                  colour = mix(green, dry, max(smoothstep(24.0, 40.0, warmth), smoothstep(0.46, 0.34, wet)));
                  colour = mix(tundra, colour, smoothstep(-4.0, 10.0, warmth));
                  colour = mix(colour, rock, smoothstep(0.05, 0.16, above));
                  colour = mix(colour, snow, smoothstep(-6.0, -14.0, warmth));
                  colour *= 0.9 + 0.2 * noise(at / max(foot * 6.0, 0.004) + u_seed);
                  colour = mix(colour, sand * 1.2, (1.0 - smoothstep(0.0, 0.006, above)) * 0.6);
              }
              // Up close: bare earth and grass in patches tens of metres across, tufts and stones metres across
              float near = water < 0.5 ? 1.0 - smoothstep(0.003, 0.02, foot) : 0.0;
              if (near > 0.0) {
                  float patches = fbm(at, 0.09, foot, 7, u_seed.yzx + 5.0);
                  float tufts = fbm(at, 0.006, foot, 4, u_seed.zxy + 9.0);
                  vec3 close = mix(colour, vec3(0.2, 0.15, 0.1), smoothstep(0.5, 0.68, patches));
                  close = mix(close, vec3(0.33, 0.3, 0.16), smoothstep(0.55, 0.75, tufts) * 0.5);
                  colour = mix(colour, close * (0.7 + 0.6 * tufts), near);
              }
              // The relief, and up close the ground's own bumps metres high, tilt the light. Their slope comes from how
              // the rise changes to the next pixel over, which costs far less than reading the height twice more.
              float bumps = near > 0.0 ? relief(at, 0.04, foot, 6, u_seed + 3.0) * 0.006 * near : 0.0;
              float rise = h * RELIEF + bumps;
              vec3 stepX = dFdx(at);
              vec3 stepY = dFdy(at);
              float riseX = dFdx(rise);
              float riseY = dFdy(rise);
              vec3 lean = n;
              vec3 sideX = cross(stepY, n);
              vec3 sideY = cross(n, stepX);
              float spread = dot(stepX, sideX);
              if (water < 0.5 && abs(spread) > 1e-14) {
                  vec3 slope = sign(spread) * (riseX * sideX + riseY * sideY) / abs(spread);
                  // Where a pixel's neighbour is sky, not ground, the slope is meaningless: it is held to a steep one
                  float steep = length(slope);
                  lean = normalize(n - slope * min(1.0, 4.0 / max(steep, 1e-6)));
              }
              float light = dot(n, u_sun);
              float day = smoothstep(-0.06, 0.2, light);
              float sun = max(dot(lean, u_sun), 0.0) * smoothstep(-0.04, 0.1, light);
              // The clouds' shadows, where the sun's ray from here crosses their deck
              sun *= 1.0 - 0.65 * cloud(at + u_sun * (CLOUDS / max(light, 0.2)), max(foot, 3.0));
              // The DropShip's, stretched away from the low sun
              if (u_shadowSize > 0.0) {
                  vec2 off = (at - u_shadow).xz;
                  vec2 away = normalize(u_sun.xz);
                  vec2 squeezed = vec2(dot(off, away) * u_sun.y, dot(off, vec2(-away.y, away.x)));
                  sun *= mix(0.22, 1.0, smoothstep(0.65, 1.05, length(squeezed) / u_shadowSize));
              }
              vec3 sky = vec3(0.5, 0.62, 0.85) * 0.14 * day * (0.5 + 0.5 * dot(lean, n));
              vec3 lit = colour * (sun * 1.7 + sky + 0.012);
              if (water > 0.5) {
                  float fresnel = 0.02 + 0.98 * pow(1.0 - max(dot(n, -ray), 0.0), 5.0);
                  lit = mix(lit, HAZE * 0.55 * day, fresnel * 0.8);
                  float glint = pow(max(dot(reflect(ray, n), u_sun), 0.0), 180.0);
                  lit += vec3(1.0, 0.92, 0.75) * glint * 1.4 * day;
              }
              if (u_lit > 0.0 && water < 0.5) {
                  float cities = smoothstep(0.8, 0.95, noise(at / 35.0 + u_seed * 3.0))
                        * smoothstep(0.55, 0.75, noise(at / 300.0 + u_seed));
                  lit += vec3(1.0, 0.62, 0.28) * cities * (1.0 - day) * 0.9 * u_lit;
              }
              // The engines' fire on the ground under the ship
              if (u_flamePower > 0.0) {
                  vec3 to = u_flame - at;
                  float d2 = dot(to, to);
                  lit += colour * vec3(1.0, 0.58, 0.28) * u_flamePower * 0.02 / (d2 + 0.0006)
                        * max(dot(lean, to * inversesqrt(d2 + 1e-9)), 0.0);
              }
              return lit;
          }

          // The sky along a ray that misses the ground: blue overhead, white haze along the horizon, black from high up
          vec3 skyGlow(vec3 oc, vec3 ray, float b, out float bright) {
              float tc = max(-b, 0.0);
              vec3 closest = oc + ray * tc;
              float rc = length(closest);
              vec3 up = closest / rc;
              float air = exp(-max(rc - u_radius, 0.0) / SCALE_HEIGHT) * SCALE_HEIGHT
                    / max(dot(up, ray), sqrt(SCALE_HEIGHT / (2.0 * u_radius)));
              float sunOn = smoothstep(-0.3, 0.3, dot(up, u_sun));
              float glow = 1.0 - exp(-air * 0.09);
              vec3 tint = mix(SKY, HAZE, 1.0 - exp(-air * 0.012));
              tint = mix(vec3(1.0, 0.45, 0.2), tint, smoothstep(-0.1, 0.35, dot(up, u_sun)));
              float toward = max(dot(ray, u_sun), 0.0);
              bright = glow * sunOn;
              return (tint * 1.1 + vec3(1.0, 0.9, 0.75) * pow(toward, 10.0) * 0.5) * bright;
          }

          void main() {
              vec3 ray = normalize(u_ahead + u_right * v_device.x * u_lens.x + u_up * v_device.y * u_lens.y);
              vec3 centre = vec3(0.0, -u_radius, 0.0);
              vec3 oc = u_eye - centre;
              float b = dot(oc, ray);
              float c = u_high * (2.0 * u_radius + u_high);
              float disc = b * b - c;
              vec3 colour;
              if (disc > 0.0 && -b - sqrt(disc) > 0.0) {
                  float t = -b - sqrt(disc);
                  vec3 at = u_eye + ray * t;
                  vec3 n = normalize(at - centre);
                  float mu = max(dot(n, -ray), 0.02);
                  float foot = max(t * u_pixel / mu, 0.0006);
                  colour = ground(at, n, ray, foot);
                  float veiled = 0.0;
                  if (u_grid > 0.0 || u_ring > 0.0) {
                      colour += grid(at.xz * 1000.0);
                  }
                  if (u_high > CLOUDS) {
                      float tc = -b - sqrt(max(b * b - (u_high - CLOUDS) * (2.0 * u_radius + u_high + CLOUDS), 0.0));
                      vec3 cat = u_eye + ray * tc;
                      vec3 cn = normalize(cat - centre);
                      float cloudFoot = max(tc * u_pixel / mu, 0.0006);
                      float covered;
                      vec4 deck = baked(cat, cloudFoot, true, covered);
                      if (covered < 1.0) {
                          deck.xy += (1.0 - covered) * deckAt(cat, cloudFoot, EXACT);
                      }
                      float dense = deck.x;
                      // The deck's tops: heaped where it stands thick, the slope of the heaps turning them to the sun
                      // or from it, as baked or, past the bake, from pixel to pixel
                      vec3 rising = vec3(deck.z, 0.0, deck.w) / max(covered, 1e-4);
                      rising -= cn * dot(rising, cn);
                      vec3 sloped = normalize(cn - rising * min(1.0, 2.0 / max(length(rising), 1e-6)));
                      vec3 tops = normalize(mix(tilted(cat, cn, heaped(deck.y)), sloped, covered));
                      if (dense > 0.0) {
                          float light = dot(cn, u_sun);
                          // Where the deck runs thicker toward the sun, the cloud stands in its own shade
                          vec3 toward = normalize(u_sun - cn * light + vec3(1e-5));
                          float lee = cloud(cat + toward * 4.0, max(cloudFoot, 1.5));
                          float shade = 1.0 - 0.5 * clamp(lee - dense * 0.4, 0.0, 1.0);
                          float facing = max(dot(tops, u_sun), 0.0) * smoothstep(-0.05, 0.15, light);
                          // Thin cloud is grey and lets the ground through; thick cloud is white
                          float thick = smoothstep(-0.01, 0.2, deck.y);
                          // Thick cloud lights its own shade, the light scattering through it
                          float bounce = 0.32 * thick * smoothstep(-0.05, 0.25, light);
                          vec3 lit = vec3(0.95, 0.95, 0.96) * (facing * 1.6 * shade * mix(0.7, 1.0, thick) + 0.025 + bounce)
                                + vec3(0.45, 0.6, 0.9) * 0.16 * smoothstep(-0.06, 0.2, light);
                          veiled = dense * mix(0.75, 0.97, thick);
                          colour = mix(colour, lit, veiled);
                      }
                  }
                  // The air between, the more of it the longer and lower the ray runs through it
                  float air = min(SCALE_HEIGHT * (1.0 - exp(-u_high / SCALE_HEIGHT)) / max(mu, 0.035), t);
                  // Under the deck the air is clear, the ground plain to see
                  air *= mix(0.55, 1.0, smoothstep(CLOUDS - 3.0, CLOUDS, u_high));
                  // Over the deck, only the air above its tops: most of the air lies under them
                  float overTops = SCALE_HEIGHT * max(exp(-CLOUDS / SCALE_HEIGHT) - exp(-u_high / SCALE_HEIGHT), 0.0);
                  air = mix(air, min(overTops / max(mu, 0.035), t), veiled);
                  // It dims what is under it, blue the least, and lights up blue itself
                  float sunOn = smoothstep(-0.25, 0.4, dot(n, u_sun));
                  vec3 through = exp(-air * vec3(0.009, 0.007, 0.005));
                  colour = colour * through + vec3(0.2, 0.4, 0.95) * 0.42 * sunOn * (1.0 - exp(-air * 0.02))
                        + HAZE * 0.3 * sunOn * (1.0 - exp(-air * 0.0045));
              } else {
                  float bright;
                  colour = skyGlow(oc, ray, b, bright);
                  if (u_high < CLOUDS) {
                      // The deck seen from under it, fading into the haze far off
                      float rc = u_radius + CLOUDS;
                      float tc = -b + sqrt(max(b * b - (dot(oc, oc) - rc * rc), 0.0));
                      vec3 cat = u_eye + ray * tc;
                      vec2 overhead = deckAt(cat, max(tc * u_pixel, 0.0006));
                      float dense = overhead.x * exp(-tc / 260.0);
                      if (dense > 0.0) {
                          float light = dot(normalize(cat - centre), u_sun);
                          // Bright where it thins at its edges, darker where it stands thick
                          vec3 under = vec3(0.9, 0.92, 0.95) * (mix(1.6, 0.8, dense) * max(light, 0.0) + 0.34)
                                * (1.0 - 0.45 * smoothstep(0.0, 0.3, overhead.y));
                          colour = mix(colour, under, dense);
                          bright = max(bright, dense);
                      }
                  }
                  if (u_high < 1.0) {
                      // Hills far off along the horizon, two ranges, the farther paler in the haze
                      float rise = dot(ray, normalize(oc));
                      float bearing = atan(ray.x, ray.z);
                      for (int i = 0; i < 2; i++) {
                          float far = 1.0 - float(i);
                          float line = (0.006 + 0.018 * fbm(vec3(cos(bearing), sin(bearing), far * 3.0) * (3.0 - far),
                                1.0, 0.001, 6, u_seed + far * 13.0)) * (1.0 - far * 0.45);
                          if (rise < line) {
                              vec3 hill = mix(vec3(0.09, 0.1, 0.08), HAZE * 0.62, 0.62 - far * 0.22);
                              colour = mix(colour, hill * smoothstep(-0.25, 0.4, dot(normalize(oc), u_sun)),
                                    smoothstep(line, line - 0.0015, rise));
                          }
                      }
                  }
                  vec3 cell = ray * 420.0;
                  vec3 f = fract(cell) - 0.5;
                  float star = step(0.993, hash(floor(cell) + 7.0)) * exp(-dot(f, f) * 30.0);
                  colour += vec3(0.85, 0.9, 1.0) * star * hash(floor(cell) + 3.0) * (1.0 - clamp(bright * 3.0, 0.0, 1.0));
                  float s = max(dot(ray, u_sun), 0.0);
                  colour += vec3(1.0, 0.95, 0.85) * (pow(s, 3000.0) * 12.0 + pow(s, 60.0) * 0.12 * (1.0 - bright));
              }
              if (u_fog > 0.0) {
                  float wisps = noise(vec3((v_device - u_drift * 0.5) * 3.0, u_time * 0.7)) * 0.6 + 0.4;
                  colour = mix(colour, vec3(0.8, 0.83, 0.86) * 0.85, clamp(u_fog * wisps * 1.25, 0.0, 1.0));
              }
              colour = colour / (1.0 + colour * 0.35);
              colour = pow(max(colour, 0.0), vec3(1.0 / 2.2));
              fragColor = vec4(colour, u_alpha);
          }
          """;

    private static final String SHIP_VERTEX = """
          #version 330 core
          in vec3 a_position;
          in vec3 a_normal;
          in vec2 a_texCoord0;
          uniform mat4 u_projView;
          uniform mat4 u_model;
          uniform mat3 u_turn;
          uniform vec3 u_middle;
          uniform float u_scale;
          uniform float u_stowed;
          out vec3 v_local;
          out vec3 v_normal;
          out vec3 v_world;
          out vec2 v_uv;
          // The model's four legs, below the belly and out past it, swing in about a hinge under the belly's rim
          // to fold away inside the hull; in the model's own units, its legs square to its axes
          const float HINGE_OUT = 0.72;
          const float HINGE_UP = -0.5;
          const float FOLD = 2.0;
          void main() {
              vec3 position = a_position;
              vec3 normal = a_normal;
              float outward = length(position.xz);
              if (u_stowed > 0.0 && position.y < -0.45 && outward > (position.y < -0.55 ? 0.62 : 0.78)) {
                  float bearing = round(atan(position.z, position.x) / 1.5707963) * 1.5707963;
                  vec2 leg = vec2(cos(bearing), sin(bearing));
                  float turn = -FOLD * u_stowed;
                  float c = cos(turn);
                  float s = sin(turn);
                  float along = dot(position.xz, leg) - HINGE_OUT;
                  float rise = position.y - HINGE_UP;
                  position.xz += leg * (along * c - rise * s - along);
                  position.y = HINGE_UP + along * s + rise * c;
                  float normalAlong = dot(normal.xz, leg);
                  normal.xz += leg * (normalAlong * c - normal.y * s - normalAlong);
                  normal.y = normalAlong * s + normal.y * c;
              }
              v_local = (position - u_middle) * u_scale;
              v_uv = a_texCoord0;
              vec4 world = u_model * vec4(v_local, 1.0);
              v_world = world.xyz;
              v_normal = normalize(u_turn * normal);
              gl_Position = u_projView * world;
          }
          """;

    /** The DropShip: its painted plates in the sun and the world's light, its heat shield glowing, engines below. */
    private static final String SHIP_FRAGMENT = """
          #version 330 core
          in vec3 v_local;
          in vec3 v_normal;
          in vec3 v_world;
          in vec2 v_uv;
          uniform sampler2D u_base;
          uniform sampler2D u_normalMap;
          uniform sampler2D u_metalRough;
          uniform vec4 u_baseFactor;
          uniform vec3 u_emissive;
          uniform float u_metallic;
          uniform float u_roughness;
          uniform vec3 u_sun;
          uniform vec3 u_axis;
          uniform vec3 u_travel;
          uniform vec3 u_bounce;
          uniform float u_plasma;
          uniform float u_heat;
          uniform float u_engine;
          uniform float u_fog;
          uniform float u_alpha;
          uniform float u_time;
          uniform float u_low;
          uniform float u_scale;
          uniform float u_ring;
          uniform float u_bell;
          out vec4 fragColor;
          """ + FIRE + """

          // The normal map's tilt, in a frame built from how the surface and its texture change across the pixel
          vec3 relief(vec3 n) {
              vec3 dx = dFdx(v_world);
              vec3 dy = dFdy(v_world);
              vec2 sx = dFdx(v_uv);
              vec2 sy = dFdy(v_uv);
              vec3 yPerp = cross(dy, n);
              vec3 xPerp = cross(n, dx);
              vec3 t = yPerp * sx.x + xPerp * sy.x;
              vec3 b = yPerp * sx.y + xPerp * sy.y;
              float size = max(dot(t, t), dot(b, b));
              if (size < 1e-20) {
                  return n;
              }
              float unit = inversesqrt(size);
              vec3 tilt = texture(u_normalMap, v_uv).xyz * 2.0 - 1.0;
              return normalize(mat3(t * unit, b * unit, n) * tilt);
          }

          void main() {
              vec3 n = normalize(v_normal);
              if (!gl_FrontFacing) {
                  n = -n;
              }
              n = relief(n);
              vec3 view = normalize(-v_world);
              vec3 paint = texture(u_base, v_uv).rgb * u_baseFactor.rgb;
              vec3 albedo = pow(paint, vec3(2.2));
              vec3 surface = texture(u_metalRough, v_uv).rgb;
              float metal = surface.b * u_metallic;
              float rough = clamp(surface.g * u_roughness, 0.12, 1.0);
              vec3 tint = mix(vec3(0.04), albedo, metal);
              float sun = max(dot(n, u_sun), 0.0);
              float below = max(dot(n, -u_axis), 0.0);
              vec3 halfway = normalize(u_sun + view);
              float a = rough * rough;
              float d = pow(max(dot(n, halfway), 0.0), 2.0) * (a * a - 1.0) + 1.0;
              float gloss = min(a * a / (3.14159 * d * d), 40.0);
              float rim = pow(1.0 - max(dot(n, view), 0.0), 3.0);
              vec3 diffuse = albedo * 1.5 * (1.0 - metal * 0.5);
              vec3 colour = diffuse * (sun * 2.1 + 0.03) + diffuse * u_bounce * (0.6 + 1.4 * below);
              // What the metal mirrors: the lit world below it, a faint sky above
              vec3 mirrored = u_bounce * 4.0 * (0.25 + 0.75 * below) + vec3(0.02, 0.03, 0.05);
              colour += tint * gloss * sun * 0.5 + tint * mirrored * (1.0 - rough * 0.6);
              colour += vec3(0.3, 0.45, 0.7) * rim * 0.12 + u_emissive;
              // The face turned into the air glows, dull red toward white, its plates and seams unevenly; the
              // sheath's light washes over the rest
              float facing = dot(n, u_travel);
              float flicker = 0.85 + 0.15 * sin(u_time * 31.0 + v_local.y * 0.7 + atan(v_local.z, v_local.x) * 6.0);
              float grain = 0.7 + 0.6 * dot(paint, vec3(0.33));
              colour += fire(u_heat * smoothstep(0.15, 0.95, facing) * grain) * 2.4 * flicker;
              vec3 sheath = vec3(1.0, 0.42, 0.16) * u_plasma * flicker;
              colour += diffuse * sheath * (0.08 + 1.2 * max(facing, 0.0)) + sheath * rim * 0.4;
              // The six bells' mouths glow under the belly, not the hub between them or the legs out past them
              float slot = floor((atan(v_local.z, v_local.x) - 0.5236) / 1.0472 + 0.5) * 1.0472 + 0.5236;
              float own = length(v_local.xz - vec2(cos(slot), sin(slot)) * u_ring);
              float base = (1.0 - smoothstep(u_low, u_low + 9.0, v_local.y))
                    * (1.0 - smoothstep(u_bell * 0.75, u_bell * 1.05, own));
              float heart = 1.0 - smoothstep(0.0, u_bell, own);
              colour += mix(vec3(1.0, 0.42, 0.14), vec3(1.0, 0.86, 0.62), heart) * base * u_engine * (1.0 + 2.0 * heart);
              colour = mix(colour, vec3(0.65, 0.68, 0.7), u_fog);
              colour = colour / (1.0 + colour * 0.35);
              colour = pow(max(colour, 0.0), vec3(1.0 / 2.2));
              fragColor = vec4(colour, u_alpha);
          }
          """;

    /**
     * The air about the ship, marched through from the camera: the plasma sheath of the entry (a shock standing off
     * the heat shield, a wake streaming back from it), the engines' plume, and the dust it raises off the ground. In
     * the ship's space, metres round the camera; the hull and the ground stop the march.
     */
    private static final String AIR_FRAGMENT = """
          #version 330 core
          in vec2 v_device;
          uniform vec3 u_right;
          uniform vec3 u_up;
          uniform vec3 u_ahead;
          uniform vec2 u_lens;
          uniform vec3 u_centre;
          uniform vec3 u_axis;
          uniform vec3 u_travel;
          uniform float u_size;
          uniform float u_nozzle;
          uniform vec3 u_engineX;
          uniform vec3 u_engineZ;
          uniform float u_ring;
          uniform float u_bell;
          uniform float u_sheath;
          uniform float u_thrust;
          uniform float u_dust;
          uniform float u_spread;
          uniform vec3 u_ground;
          uniform float u_floor;
          uniform vec3 u_bounds;
          uniform float u_reach;
          uniform vec3 u_sun;
          uniform float u_time;
          uniform float u_alpha;
          out vec4 fragColor;
          """ + NOISE + FIRE + """

          const int STEPS = 56;

          // The shock before the heat shield, the hot layer behind it, and the wake cooling as it streams back
          vec4 sheath(vec3 p) {
              float r = u_size;
              float z = dot(p, u_travel);
              float across = length(p - u_travel * z);
              if (z > r * 1.6 || -z > r * 14.0 || across > r * 3.4 + max(-z, 0.0) * 0.25) {
                  return vec4(0.0);
              }
              vec3 flow = (p - u_travel * (z * 0.7 - u_time * 120.0)) / r;
              float churn = gradient(flow * 1.6) + 0.5 * gradient(flow * 3.4 + 7.0);
              float front = r * 1.2 - across * across / (r * 2.4) + churn * r * 0.06;
              float behind = front - z;
              float shell = exp(-pow(behind / (r * 0.11), 2.0));
              float layer = smoothstep(-r * 0.02, r * 0.12, behind) * exp(-max(behind, 0.0) / (r * 0.3));
              float back = exp(-max(-z, 0.0) / (r * 1.4)) * smoothstep(r * 3.2, r * 1.2, across);
              float hot = layer * back;
              float trail = max(-z, 0.0);
              float width = r * (0.8 + 0.16 * trail / r);
              // Round the travel, the wake runs in streaks peeling off the shield's rim
              vec3 side = normalize(cross(u_travel, abs(u_travel.y) < 0.9 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
              vec3 rest = p - u_travel * z;
              float around = atan(dot(rest, cross(u_travel, side)), dot(rest, side));
              float lanes = gradient(vec3(cos(around) * 2.6, sin(around) * 2.6, trail / r * 0.5 - u_time * 3.0));
              float streaks = smoothstep(-0.1, 0.45, lanes) * (0.4 + 0.6 * smoothstep(r * 0.3, r * 1.0, across));
              float wake = exp(-pow(across / width, 2.0) * 2.2) * smoothstep(-r * 0.2, r * 0.6, -z)
                    * exp(-trail / (r * 3.5)) * max(0.4 + 0.9 * churn, 0.0) * streaks;
              // Hottest in the layer on the shield, a faint pink at the shock, cooling to red down the wake
              vec3 light = fire(clamp(hot * 0.7, 0.0, 0.7)) * hot + vec3(1.0, 0.38, 0.5) * shell * back * 0.12
                    + fire(0.28 + 0.3 * exp(-trail / (r * 1.5))) * wake * 0.6;
              return vec4(light * 0.016, (hot + wake * 0.5) * 0.004) * u_sheath;
          }

          // The ionized trail streaming far back from the shield, past the bounds the march runs in: a glowing tube,
          // widening and cooling down its length, summed along the ray where it passes closest to the tube's axis
          vec3 trail(vec3 ray, float nearest) {
              float r = u_size;
              vec3 back = -u_travel;
              float b = dot(ray, back);
              float level = max(1.0 - b * b, 1e-4);
              float s = max((b * dot(ray, u_centre) - dot(back, u_centre)) / level, 0.0);
              vec3 core = u_centre + back * s;
              float t = dot(core, ray);
              if (t <= 0.0 || t > nearest) {
                  return vec3(0.0);
              }
              vec3 off = ray * t - core;
              float width = r * (0.6 + 0.05 * s / r);
              float tube = exp(-dot(off, off) / (width * width)) * width * 1.77 / max(sqrt(level), 0.25);
              // Streaks along the trail, by how far across it the ray passes, as seen from here
              float across = dot(off, normalize(cross(back, ray) + vec3(1e-6))) / width;
              float lanes = max(0.5 + 0.9 * gradient(vec3(across * 1.6, s / r * 0.1 - u_time * 2.5, 3.0)), 0.0);
              float heat = exp(-s / (r * 6.0));
              float glow = (heat + 0.15 * exp(-s / (r * 26.0))) * smoothstep(r * 0.8, r * 3.0, s);
              return fire(0.2 + 0.42 * heat) * vec3(1.0, 0.72, 0.6) * glow * tube * lanes * 0.015 * u_sheath;
          }

          // The engines' plume: out of each of the six bells a blue-white core in shock diamonds inside an orange flame,
          // the flames running together into one a little way down
          vec3 plume(vec3 p) {
              float r = u_size;
              float z = -dot(p, u_axis) - u_nozzle;
              if (z < -r * 0.2) {
                  return vec3(0.0);
              }
              vec3 level = p - u_axis * dot(p, u_axis);
              float across = length(level);
              float down = max(z, 0.0);
              if (across > r * 0.9 + down * 0.4 || down > r * 7.0) {
                  return vec3(0.0);
              }
              // How far off the axis of the nearest bell
              vec2 plan = vec2(dot(level, u_engineX), dot(level, u_engineZ));
              float slot = floor((atan(plan.y, plan.x) - 0.5236) / 1.0472 + 0.5) * 1.0472 + 0.5236;
              float own = length(plan - vec2(cos(slot), sin(slot)) * u_ring);
              float core = exp(-pow(own / (u_bell * 0.6 + down * 0.025), 2.0)) * exp(-down / (r * 0.8));
              float jet = exp(-pow(own / (u_bell * 1.1 + down * 0.12), 2.0));
              float whole = exp(-pow(across / (u_ring * 0.85 + down * 0.07), 2.0));
              float body = mix(jet, whole, smoothstep(r * 0.3, r * 2.5, down)) * exp(-down / (r * 1.3));
              float diamonds = 0.75 + 0.25 * cos(down / u_bell * 1.6);
              float flicker = 0.8 + 0.5 * gradient(p * 0.08 + u_axis * u_time * 9.0);
              vec3 light = vec3(0.75, 0.85, 1.0) * core * diamonds * 3.0 + vec3(1.0, 0.5, 0.18) * body * flicker * 0.6;
              return light * u_thrust * 0.07 * smoothstep(-r * 0.2, 0.0, z);
          }

          void main() {
              vec3 ray = normalize(u_ahead + u_right * v_device.x * u_lens.x + u_up * v_device.y * u_lens.y);
              // The hull, a squat spheroid, and the ground hide what's behind them
              float nearest = 1e9;
              vec3 from = -u_centre;
              float squash = 1.0 / 0.8 - 1.0;
              vec3 o = from + u_axis * dot(from, u_axis) * squash;
              vec3 d = ray + u_axis * dot(ray, u_axis) * squash;
              float hb = dot(o, d);
              float hd = hb * hb - dot(d, d) * (dot(o, o) - u_size * u_size * 0.81);
              if (hd > 0.0) {
                  float hit = (-hb - sqrt(hd)) / dot(d, d);
                  if (hit > 0.0) {
                      nearest = hit;
                  }
              }
              float fall = dot(ray, u_ground);
              if (fall < 0.0) {
                  nearest = min(nearest, u_floor / fall);
              }
              vec3 light = u_sheath > 0.0 ? trail(ray, nearest) : vec3(0.0);
              float b = dot(u_bounds, ray);
              float disc = b * b - dot(u_bounds, u_bounds) + u_reach * u_reach;
              float t0 = disc > 0.0 ? max(b - sqrt(disc), 0.5) : 0.0;
              float t1 = disc > 0.0 ? min(b + sqrt(disc), nearest) : 0.0;
              if (t1 <= t0) {
                  if (dot(light, light) <= 0.0) {
                      discard;
                  }
                  fragColor = vec4(pow(light / (1.0 + light * 0.35), vec3(1.0 / 2.2)), 0.0) * u_alpha;
                  return;
              }
              float dt = (t1 - t0) / float(STEPS);
              float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
              vec3 under = u_centre - u_ground * (dot(u_centre, u_ground) - u_floor);
              vec3 dusty = vec3(0.0);
              float clear = 1.0;
              for (int i = 0; i < STEPS; i++) {
                  vec3 q = ray * (t0 + (float(i) + jitter) * dt);
                  vec3 p = q - u_centre;
                  vec3 glow = vec3(0.0);
                  float fade = 0.0;
                  if (u_sheath > 0.0) {
                      vec4 air = sheath(p);
                      glow += air.rgb;
                      fade += air.a;
                  }
                  if (u_thrust > 0.0) {
                      glow += plume(p);
                  }
                  light += clear * glow * dt;
                  clear *= exp(-fade * dt);
                  if (u_dust > 0.0) {
                      // Dust thrown off the ground, rolling out in a ring, lit by the sun and the engines
                      float high = dot(q, u_ground) - u_floor;
                      vec3 level = q - u_ground * dot(q, u_ground) - (under - u_ground * dot(under, u_ground));
                      float outward = length(level);
                      float front = (outward - u_spread) / (u_size * 0.9);
                      float ring = exp(-front * front) + 0.35 * smoothstep(u_spread, u_spread * 0.4, outward);
                      float tall = u_size * (0.18 + 0.45 * u_dust) * (0.5 + smoothstep(0.0, u_spread, outward));
                      // Held within a few of its heights and widths, inside the bounds the march runs in
                      float reach = u_dust * ring * exp(-max(high, 0.0) / tall) * smoothstep(tall * 3.5, tall * 2.0, high)
                            * smoothstep(u_spread + u_size * 2.1, u_spread + u_size * 1.6, outward);
                      if (reach < 0.003) {
                          continue;
                      }
                      vec3 roll = q * 0.045 - normalize(level + vec3(1e-4)) * u_time * 0.9 - u_ground * u_time * 0.3;
                      float puff = max(0.55 + 0.9 * gradient(roll) + 0.45 * gradient(q * 0.11 + 3.0), 0.0);
                      float dense = reach * puff * 0.07;
                      if (dense > 0.0) {
                          float a = 1.0 - exp(-dense * dt);
                          vec3 lit = vec3(0.55, 0.5, 0.42) * (0.75 * max(dot(u_ground, u_sun), 0.0) + 0.2)
                                + vec3(1.0, 0.55, 0.25) * u_thrust * 2.0 * exp(-outward / (u_size * 1.5))
                                * exp(-max(high, 0.0) / u_size);
                          dusty += clear * a * lit;
                          clear *= 1.0 - a;
                      }
                  }
              }
              // The glow adds its light; the dust covers what is behind it, so its colour is put in the screen's gamma
              // before it is weighed by how much it covers, or thin dust would show as a pale haze
              float covered = 1.0 - clear;
              vec3 glow = pow(max(light / (1.0 + light * 0.35), 0.0), vec3(1.0 / 2.2));
              vec3 dust = dusty / max(covered, 1e-4);
              dust = pow(max(dust / (1.0 + dust * 0.35), 0.0), vec3(1.0 / 2.2)) * covered;
              fragColor = vec4(glow + dust, covered) * u_alpha;
          }
          """;

    /** The air, drawn at a lower resolution, laid over the screen; its colour is premultiplied by its alpha. */
    private static final String COMPOSE_FRAGMENT = """
          #version 330 core
          in vec2 v_device;
          uniform sampler2D u_air;
          out vec4 fragColor;
          void main() {
              fragColor = texture(u_air, v_device * 0.5 + 0.5);
          }
          """;

    /**
     * The cloud between the camera and the ship as they fall through the deck: billows streaming up past the camera,
     * thickening and thinning, the ship lost in them and found again.
     */
    private static final String VEIL_FRAGMENT = """
          #version 330 core
          in vec2 v_device;
          uniform float u_aspect;
          uniform float u_fog;
          uniform float u_near;
          uniform float u_time;
          uniform float u_alpha;
          uniform vec2 u_drift;
          out vec4 fragColor;
          """ + NOISE + """

          void main() {
              // Streaming past against the ship's way, the nearer billows the faster
              vec2 at = v_device * vec2(u_aspect, 1.0);
              float billow = noise(vec3((at - u_drift) * 1.1, u_time * 0.3)) * 0.55
                    + noise(vec3((at - u_drift * 1.6) * 2.7, u_time * 0.5 + 5.0)) * 0.3
                    + noise(vec3((at - u_drift * 2.4) * 6.5, u_time * 0.8 + 9.0)) * 0.15;
              // Nearing the deck, stray wisps stream past; going in, more, closing over the ship; in the thick of it a bank
              // sweeps over all now and then, and now and then a gap opens on the ship
              float bank = noise(vec3(0.0, u_time * 0.9, 3.0));
              float lumps = billow + (bank - 0.5) * 0.5 * u_fog;
              float edge = mix(mix(0.95, 0.68, u_near), 0.3, u_fog);
              float thick = smoothstep(edge - 0.1, edge + 0.14, lumps);
              vec3 colour = mix(vec3(0.6, 0.63, 0.67), vec3(0.88, 0.9, 0.93), billow);
              fragColor = vec4(colour, max(0.92 * thick, 0.3 * smoothstep(0.5, 1.0, u_fog)) * u_alpha);
          }
          """;

    /** The star swelling as the camera dives on it: a white core in a blue halo. */
    private static final String FLARE_FRAGMENT = """
          #version 330 core
          in vec2 v_device;
          uniform vec2 u_at;
          uniform float u_aspect;
          uniform float u_size;
          uniform float u_power;
          out vec4 fragColor;
          void main() {
              float r = length((v_device - u_at) * vec2(u_aspect, 1.0)) / u_size;
              float core = exp(-r * r * 5.0);
              float halo = exp(-r * 1.8) * 0.4;
              vec3 colour = mix(vec3(0.42, 0.72, 1.0), vec3(1.0, 0.97, 0.9), core);
              fragColor = vec4(colour * (core + halo) * u_power, 1.0);
          }
          """;

    private final Ground ground;
    private final float scale;
    private final Vector2 star = new Vector2();
    private final PerspectiveCamera shipCamera = new PerspectiveCamera(FIELD_OF_VIEW, 1, 1);
    private final Vector3 eye = new Vector3();
    private final Vector3 right = new Vector3();
    private final Vector3 up = new Vector3();
    private final Vector3 ahead = new Vector3();
    private final Vector3 radial = new Vector3();
    private final Vector3 shipAt = new Vector3();
    /** The ship's top, its heading through the air, its place in the landing zone's km, and its turn about its top. */
    private final Vector3 axis = new Vector3();
    private final Vector3 travel = new Vector3();
    private final Vector3 shipKm = new Vector3();
    /** The line the ship's model turns its side to, square to its top; zero for any. */
    private final Vector3 hinge = new Vector3();
    private float roll;
    private float fov = FIELD_OF_VIEW;
    /** How far the cloud about the camera has streamed across the picture, and when it last did. */
    private final Vector2 drift = new Vector2();
    private float driftTime;
    /** The ship model's middle and scale to metres, and how far its feet are below its middle in metres. */
    private final Vector3 middle = new Vector3();
    private float shipScale = 1;
    private float shipLow;

    private final Matrix4 model = new Matrix4();
    private final Matrix3 turn = new Matrix3();
    private ShaderProgram worldShader;
    private ShaderProgram shipShader;
    private ShaderProgram airShader;
    private ShaderProgram composeShader;
    /** The air is drawn at half the screen's resolution, then laid over it. */
    private FrameBuffer airBuffer;
    private ShaderProgram flareShader;
    private ShaderProgram veilShader;
    private int noiseTable;
    private int cloudTable;
    private Mesh screen;
    private @Nullable GlbProp ship;
    private SpriteBatch batch;
    private Texture white;
    private BitmapFont captionFont;
    private BitmapFont nameFont;
    private BitmapFont readoutFont;
    private BitmapFont tickFont;
    private BitmapFont warningFont;
    private final GlyphLayout layout = new GlyphLayout();
    private final FrameLog frames = new FrameLog();
    private final CompletableFuture<GlbProp.Read> shipRead;
    private String name = "";
    private float width = 1;
    private float height = 1;
    /** The camera's altitude in km, and the ship's. */
    private float high;
    private float shipHigh;
    private float clock;
    /** 1 falling, 0 done. */
    private int heading;
    private boolean starSeen;
    private float time;

    /**
     * @param shipRead the DropShip being read, started early with {@link #readShip} so the drop does not wait on it
     */
    Planetfall(Ground ground, float scale, CompletableFuture<GlbProp.Read> shipRead) {
        this.ground = ground;
        this.scale = scale;
        this.shipRead = shipRead;
    }

    /** Starts reading the DropShip in the background; its owner disposes the read if no drop takes it. */
    static CompletableFuture<GlbProp.Read> readShip() {
        return CompletableFuture.supplyAsync(() -> GlbProp.read(SHIP));
    }

    /**
     * Compiles the fall's shaders and lets them go, so the driver has them cached when the fall starts: a first
     * compile takes most of a second, which shows when the screen opens far less than when the fall starts.
     */
    static void warmShaders() {
        for (String[] stages : new String[][] { { SCREEN_VERTEX, WORLD_FRAGMENT }, { SHIP_VERTEX, SHIP_FRAGMENT },
                                                { SCREEN_VERTEX, AIR_FRAGMENT }, { SCREEN_VERTEX, COMPOSE_FRAGMENT },
                                                { SCREEN_VERTEX, FLARE_FRAGMENT },
                                                { SCREEN_VERTEX, VEIL_FRAGMENT },
                                                { SCREEN_VERTEX, BAKE_FRAGMENT },
                                                { SCREEN_VERTEX, CLOUD_BAKE_FRAGMENT } }) {
            HoloTableView.compile(stages[0], stages[1]).dispose();
        }
    }

    void create() {
        worldShader = HoloTableView.compile(SCREEN_VERTEX, WORLD_FRAGMENT);
        shipShader = HoloTableView.compile(SHIP_VERTEX, SHIP_FRAGMENT);
        airShader = HoloTableView.compile(SCREEN_VERTEX, AIR_FRAGMENT);
        composeShader = HoloTableView.compile(SCREEN_VERTEX, COMPOSE_FRAGMENT);
        flareShader = HoloTableView.compile(SCREEN_VERTEX, FLARE_FRAGMENT);
        veilShader = HoloTableView.compile(SCREEN_VERTEX, VEIL_FRAGMENT);
        screen = new Mesh(true, 4, 6, VertexAttribute.Position());
        screen.setVertices(new float[] { -1, -1, 0, 1, -1, 0, 1, 1, 0, -1, 1, 0 });
        screen.setIndices(new short[] { 0, 1, 2, 2, 3, 0 });
        bakeNoise();
        bakeClouds();
        try {
            ship = GlbProp.load(shipRead.join());
            middle.set(ship.min()).add(ship.max()).scl(0.5f);
            shipScale = SHIP_BREADTH / Math.max(1e-3f, ship.max().x - ship.min().x);
            shipLow = (middle.y - ship.min().y) * shipScale;
        } catch (RuntimeException e) {
            LOGGER.warn("No DropShip for the planetfall: {}", e.getMessage());
        }
        batch = new SpriteBatch();
        Pixmap pixel = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixel.setColor(Color.WHITE);
        pixel.fill();
        white = new Texture(pixel);
        pixel.dispose();
        name = UiTheme.upper(ground.name());
        float px = scale * Gdx.graphics.getBackBufferWidth() / (float) Math.max(1, Gdx.graphics.getWidth());
        String characters = FreeTypeFontGenerator.DEFAULT_CHARS + name
              + UiTheme.upper(getText("NewCampaign.landing.brace") + getText("NewCampaign.landing.touchdown"));
        captionFont = font(UiTheme.CONDENSED_SEMIBOLD, 12 * px, 0.16f, characters);
        nameFont = font(UiTheme.CONDENSED_BOLD, 46 * px, 0.04f, characters);
        readoutFont = font(UiTheme.CONDENSED_SEMIBOLD, 17 * px, 0.08f, characters);
        tickFont = font(UiTheme.CONDENSED_MEDIUM, 10.5f * px, 0.08f, characters);
        warningFont = font(UiTheme.CONDENSED_BOLD, 24 * px, 0.24f, characters);
        resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        // The driver finishes a program on its first draw: the air's first comes mid-fall, so it's drawn once now
        resizeAir();
        airBuffer.begin();
        Gdx.gl.glEnable(GL20.GL_SCISSOR_TEST);
        Gdx.gl.glScissor(0, 0, 1, 1);
        airShader.bind();
        screen.render(airShader, GL20.GL_TRIANGLES);
        composeShader.bind();
        screen.render(composeShader, GL20.GL_TRIANGLES);
        Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
        airBuffer.end();
    }

    private static BitmapFont font(int instance, float size, float tracking, String characters) {
        FreeTypeFontGenerator generator = UiTheme.generator(Configuration.fontsDir(), UiTheme.ROBOTO, instance);
        try {
            FreeTypeFontGenerator.FreeTypeFontParameter settings = new FreeTypeFontGenerator.FreeTypeFontParameter();
            settings.size = Math.max(6, Math.round(size));
            settings.spaceX = Math.round(tracking * size);
            settings.characters = characters;
            settings.minFilter = Texture.TextureFilter.Linear;
            settings.magFilter = Texture.TextureFilter.Linear;
            BitmapFont font = generator.generateFont(settings);
            font.setUseIntegerPositions(true);
            return font;
        } finally {
            generator.dispose();
        }
    }

    void resize(int width, int height) {
        if (width > 0 && height > 0) {
            this.width = width;
            this.height = height;
        }
    }

    /** Starts the fall from the home world's star. */
    void drop() {
        clock = 0;
        heading = 1;
        starSeen = false;
        frames.start();
    }

    /** Ends the fall at once: the ship down, its scene fading off. */
    void skip() {
        if (heading > 0) {
            clock = Math.max(clock, REVEAL);
        }
    }

    boolean active() {
        return heading != 0;
    }

    /** Whether the ship is down and the scene fading off what is under it, or the fall is over. */
    boolean down() {
        return heading == 0 || clock >= REVEAL;
    }

    /** How bright the star map under the fall shows, 0 to 1. */
    float mapLight() {
        if (heading == 0) {
            return 1;
        }
        return (1 - 0.5f * smooth(clock / 0.9f)) * (1 - sceneAlpha());
    }

    /** Puts the star the world rises from, in normalised device coordinates; null when it's off screen. */
    void star(@Nullable Vector2 device) {
        starSeen = device != null;
        if (device != null) {
            star.set(device);
        }
    }

    /** Moves the fall {@code delta} seconds on. */
    void advance(float delta) {
        if (heading == 0) {
            return;
        }
        time += delta;
        frames.frame(Gdx.graphics.getDeltaTime(), clock);
        clock += delta;
        if (clock >= END) {
            clock = 0;
            heading = 0;
            LOGGER.info("Planetfall played {}x{} on {}: {}", Gdx.graphics.getBackBufferWidth(),
                  Gdx.graphics.getBackBufferHeight(), Gdx.gl.glGetString(GL20.GL_RENDERER), frames.summary());
        }
    }


    /** Draws the fall over what's already drawn. */
    void render() {
        if (heading == 0) {
            return;
        }
        frames.drawStarts();
        aim();
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        Gdx.gl.glDepthMask(false);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        // What's under keeps its alpha: the screen stays opaque for captures read back from it
        Gdx.gl.glBlendFuncSeparate(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, GL20.GL_ZERO, GL20.GL_ONE);
        float alpha = sceneAlpha();
        boolean shipShows = ship != null && clock > SHIP_TIME[0];
        if (alpha > 0) {
            drawWorld(alpha);
        }
        if (shipShows && alpha > 0) {
            drawShip(alpha);
            drawAir(alpha);
        }
        float fog = fog();
        float near = near();
        if ((fog > 0 || near > 0) && alpha > 0) {
            veilShader.bind();
            bindNoise(veilShader);
            set(veilShader, "u_aspect", width / Math.max(1, height));
            set(veilShader, "u_fog", fog);
            set(veilShader, "u_near", near);
            set(veilShader, "u_time", time);
            set(veilShader, "u_alpha", alpha);
            set(veilShader, "u_drift", drift.x, drift.y);
            screen.render(veilShader, GL20.GL_TRIANGLES);
        }
        Gdx.gl.glBlendFuncSeparate(GL20.GL_ONE, GL20.GL_ONE, GL20.GL_ZERO, GL20.GL_ONE);
        float flare = smooth(clock / 0.3f) * (1 - smooth((clock - 0.45f) / 0.55f));
        if (flare > 0) {
            float shift = starSeen ? 1 - smooth((clock - 0.5f) / 0.5f) : 0;
            flareShader.bind();
            set(flareShader, "u_at", star.x * shift, star.y * shift);
            set(flareShader, "u_aspect", width / Math.max(1, height));
            set(flareShader, "u_size", MathUtils.lerp(0.04f, 0.4f, Interpolation.pow2Out.apply(Math.min(1,
                  clock / 0.7f))));
            set(flareShader, "u_power", flare);
            screen.render(flareShader, GL20.GL_TRIANGLES);
        }
        Gdx.gl.glBlendFuncSeparate(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, GL20.GL_ZERO, GL20.GL_ONE);
        drawReadout();
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthMask(true);
        frames.drawEnds();
    }

    /** The camera's basis and lens, shared by the shaders that trace rays from it. */
    private void setLens(ShaderProgram shader) {
        float lensY = MathUtils.tanDeg(fov / 2);
        set(shader, "u_right", right.x, right.y, right.z);
        set(shader, "u_up", up.x, up.y, up.z);
        set(shader, "u_ahead", ahead.x, ahead.y, ahead.z);
        set(shader, "u_lens", lensY * width / Math.max(1, height), lensY);
        set(shader, "u_sun", SUN.x, SUN.y, SUN.z);
        set(shader, "u_time", time);
    }

    private void drawWorld(float alpha) {
        boolean landing = clock >= ZONE;
        worldShader.bind();
        bindNoise(worldShader);
        setLens(worldShader);
        set(worldShader, "u_eye", eye.x, eye.y, eye.z);
        set(worldShader, "u_pixel", 2 * MathUtils.tanDeg(fov / 2) / Math.max(1, Gdx.graphics.getBackBufferHeight()));
        set(worldShader, "u_high", high);
        set(worldShader, "u_radius", ground.radius());
        setWorld(worldShader);
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0 + CLOUD_UNIT);
        Gdx.gl.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, cloudTable);
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0);
        worldShader.setUniformi("u_clouds", CLOUD_UNIT);
        set(worldShader, "u_heat", ground.temperature());
        set(worldShader, "u_lit", ground.lit() ? 1 : 0);
        set(worldShader, "u_alpha", alpha);
        set(worldShader, "u_fog", fog() * fog());
        set(worldShader, "u_drift", drift.x, drift.y);
        set(worldShader, "u_grid", landing ? smooth((clock - ZONE - 1.7f) / 0.5f) : 0);
        set(worldShader, "u_front", Math.max(0, (clock - ZONE - 1.8f) * 520));
        set(worldShader, "u_ring", landing ? smooth((clock - ZONE - 1.5f) / 0.5f) : 0);
        float feet = shipKm.y - shipLow / 1000;
        set(worldShader, "u_flame", shipKm.x, feet, shipKm.z);
        set(worldShader, "u_flamePower", landing ? thrust() * (float) Math.exp(-feet / 0.12f) : 0);
        // The ship's shadow falls along the sun's ray from it to the ground
        set(worldShader, "u_shadow", shipKm.x - SUN.x * shipKm.y / SUN.y, 0, shipKm.z - SUN.z * shipKm.y / SUN.y);
        set(worldShader, "u_shadowSize", landing ? SHIP_BREADTH / 2 / 1000 * 0.85f : 0);
        screen.render(worldShader, GL20.GL_TRIANGLES);
    }

    private void drawShip(float alpha) {
        GlbProp drawn = ship;
        if (drawn == null) {
            return;
        }
        Gdx.gl.glDepthMask(true);
        Gdx.gl.glClear(GL20.GL_DEPTH_BUFFER_BIT);
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        shipShader.bind();
        shipShader.setUniformMatrix("u_projView", shipCamera.combined);
        shipShader.setUniformMatrix("u_model", model);
        shipShader.setUniformMatrix("u_turn", turn);
        set(shipShader, "u_middle", middle.x, middle.y, middle.z);
        set(shipShader, "u_scale", shipScale);
        set(shipShader, "u_ring", BELL_RING * shipScale);
        set(shipShader, "u_bell", BELL_MOUTH * shipScale);
        set(shipShader, "u_stowed", 1 - smooth((clock - GEAR) / GEAR_TAKES));
        set(shipShader, "u_sun", SUN.x, SUN.y, SUN.z);
        set(shipShader, "u_axis", radial.x, radial.y, radial.z);
        set(shipShader, "u_travel", travel.x, travel.y, travel.z);
        set(shipShader, "u_bounce", 0.05f, 0.08f, 0.12f);
        set(shipShader, "u_plasma", sheath());
        set(shipShader, "u_heat", hullHeat());
        set(shipShader, "u_engine", thrust());
        set(shipShader, "u_fog", fog() * 0.45f);
        set(shipShader, "u_alpha", alpha);
        set(shipShader, "u_time", time);
        set(shipShader, "u_low", -shipLow);
        drawn.draw(shipShader, Map.of());
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0);
        Gdx.gl.glDepthMask(false);
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
    }

    /** The plasma, the plume and the dust about the ship, over it and the world, light added and dust laid over. */
    private void drawAir(float alpha) {
        float sheath = sheath();
        float thrust = thrust();
        float dust = dust();
        if (sheath <= 0 && thrust <= 0 && dust <= 0) {
            return;
        }
        float size = SHIP_BREADTH / 2;
        float floor = -high * 1000;
        Vector3 under = new Vector3(shipAt).mulAdd(radial, floor - shipAt.dot(radial));
        float feet = shipAt.dot(radial) - floor - shipLow;
        Vector3 bounds = new Vector3();
        float reach;
        if (sheath > 0) {
            bounds.set(shipAt).mulAdd(travel, -size * 1.6f);
            reach = size * 5.4f;
        } else if (clock >= ZONE && feet < size * 5) {
            // Low over the ground: the ship, its plume and the dust round where it sets down
            bounds.set(shipAt).add(under).scl(0.5f);
            // The dust stands in a squat cylinder round where it sets down: as wide as it has spread, a few of its
            // heights tall
            float wide = spread() + size * 2.1f;
            float tall = size * 0.63f * 1.5f * 3.5f;
            reach = shipAt.dst(under) / 2 + Math.max(size * 2.6f, (float) Math.sqrt(wide * wide + tall * tall));
        } else {
            bounds.set(shipAt).mulAdd(axis, -(shipLow + size * 2.2f));
            reach = size * 4.2f;
        }
        resizeAir();
        airBuffer.begin();
        Gdx.gl.glClearColor(0, 0, 0, 0);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        airShader.bind();
        bindNoise(airShader);
        setLens(airShader);
        set(airShader, "u_centre", shipAt.x, shipAt.y, shipAt.z);
        set(airShader, "u_axis", axis.x, axis.y, axis.z);
        set(airShader, "u_travel", travel.x, travel.y, travel.z);
        set(airShader, "u_size", size);
        set(airShader, "u_nozzle", (middle.y - BELL_LOW) * shipScale);
        Vector3 engineX = new Vector3(Vector3.X).rot(model);
        Vector3 engineZ = new Vector3(Vector3.Z).rot(model);
        set(airShader, "u_engineX", engineX.x, engineX.y, engineX.z);
        set(airShader, "u_engineZ", engineZ.x, engineZ.y, engineZ.z);
        set(airShader, "u_ring", BELL_RING * shipScale);
        set(airShader, "u_bell", BELL_MOUTH * shipScale);
        set(airShader, "u_sheath", sheath);
        set(airShader, "u_thrust", thrust);
        set(airShader, "u_dust", dust);
        set(airShader, "u_spread", spread());
        set(airShader, "u_ground", radial.x, radial.y, radial.z);
        set(airShader, "u_floor", floor);
        set(airShader, "u_bounds", bounds.x, bounds.y, bounds.z);
        set(airShader, "u_reach", reach);
        set(airShader, "u_alpha", alpha * (1 - fog() * 0.8f));
        screen.render(airShader, GL20.GL_TRIANGLES);
        airBuffer.end();
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFuncSeparate(GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA, GL20.GL_ZERO, GL20.GL_ONE);
        composeShader.bind();
        airBuffer.getColorBufferTexture().bind(0);
        composeShader.setUniformi("u_air", 0);
        screen.render(composeShader, GL20.GL_TRIANGLES);
        Gdx.gl.glBlendFuncSeparate(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, GL20.GL_ZERO, GL20.GL_ONE);
    }

    /** Fits the air's buffer to half the screen. */
    private void resizeAir() {
        int across = Math.max(1, Gdx.graphics.getBackBufferWidth() / 2);
        int tall = Math.max(1, Gdx.graphics.getBackBufferHeight() / 2);
        if (airBuffer == null || airBuffer.getWidth() != across || airBuffer.getHeight() != tall) {
            if (airBuffer != null) {
                airBuffer.dispose();
            }
            airBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, across, tall, false);
            airBuffer.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        }
    }

    /** The telemetry: the stage of the fall and the world, the altitude, and a ladder of altitudes the ship falls down. */
    private void drawReadout() {
        float shown = smooth((clock - 0.85f) / 0.45f) * (1 - smooth((clock - REVEAL + 0.4f) / 0.6f));
        if (shown <= 0) {
            return;
        }
        float w = Gdx.graphics.getBackBufferWidth();
        float h = Gdx.graphics.getBackBufferHeight();
        float px = scale * w / Math.max(1, width);
        batch.getProjectionMatrix().setToOrtho2D(0, 0, w, h);
        batch.begin();
        Color mint = new Color(UiTheme.MINT);
        Color text = new Color(UiTheme.TEXT);
        float x = 56 * px;
        float y = 64 * px;
        float falling = clock > SHIP_TIME[0] ? shipHigh : high;
        String stage = getText(clock < ENTRY ? "NewCampaign.landing.orbit" : clock < ZONE ? "NewCampaign.landing.entry"
              : "NewCampaign.landing.zone");
        float change = Math.min(Math.abs(clock - ENTRY), Math.abs(clock - ZONE));
        float stageShown = shown * smooth(change / 0.2f);
        readoutFont.setColor(text.r, text.g, text.b, shown);
        String altitude = UiTheme.upper(getFormattedText("NewCampaign.landing.altitude", kilometres(falling)));
        readoutFont.draw(batch, altitude, x, y);
        layout.setText(nameFont, name);
        float nameTop = y + 14 * px + layout.height;
        nameFont.setColor(text.r, text.g, text.b, shown);
        nameFont.draw(batch, name, x, nameTop);
        // The stage's small mint caption sits on a dark tag, or it is lost against the sky and the ground; the tag's
        // edge lines up with the name and the altitude under it
        String caption = UiTheme.upper(stage);
        float captionTop = nameTop + 14 * px + captionFont.getCapHeight();
        layout.setText(captionFont, caption);
        float tagX = 7 * px;
        float tagY = 5 * px;
        batch.setColor(0, 0, 0, stageShown * 0.4f);
        batch.draw(white, x, captionTop - layout.height - tagY, layout.width + tagX * 2, layout.height + tagY * 2);
        captionFont.setColor(mint.r, mint.g, mint.b, stageShown);
        captionFont.draw(batch, caption, x + tagX, captionTop);

        // The ladder: altitudes on a log scale up the right-hand side, the ship's marked on it. A dark plate keeps it
        // legible against the bright sky, and the stretch already fallen through is lit.
        float ladderX = w - 64 * px;
        float bottom = h * 0.3f;
        float top = h * 0.7f;
        float line = Math.max(1, 1.5f * px);
        batch.setColor(0, 0, 0, shown * 0.32f);
        batch.draw(white, ladderX - 52 * px, bottom - 16 * px, 76 * px, top - bottom + 32 * px);
        float my = ladderY(falling, bottom, top);
        batch.setColor(text.r, text.g, text.b, shown * 0.45f);
        batch.draw(white, ladderX, bottom, line * 1.5f, my - bottom);
        batch.setColor(mint.r, mint.g, mint.b, shown * 0.85f);
        batch.draw(white, ladderX, my, line * 1.5f, top - my);
        for (float tick : new float[] { 1, 10, 100, 1000 }) {
            float ty = ladderY(tick, bottom, top);
            batch.setColor(text.r, text.g, text.b, shown * 0.9f);
            batch.draw(white, ladderX - 10 * px, ty, 10 * px, line);
            tickFont.setColor(text.r, text.g, text.b, shown * 0.95f);
            String label = String.format(Locale.ROOT, "%,d", (int) tick);
            layout.setText(tickFont, label);
            tickFont.draw(batch, label, ladderX - 16 * px - layout.width, ty + layout.height / 2);
        }
        for (float minor : new float[] { 2, 5, 20, 50, 200, 500 }) {
            batch.setColor(text.r, text.g, text.b, shown * 0.6f);
            batch.draw(white, ladderX - 5 * px, ladderY(minor, bottom, top), 5 * px, line);
        }
        batch.setColor(mint.r, mint.g, mint.b, shown);
        batch.draw(white, ladderX - 4 * px, my - 1.5f * px, 18 * px, 3 * px);
        batch.draw(white, ladderX + 14 * px, my - 7 * px, 3 * px, 14 * px);
        drawWarning(w, h, px, shown);
        batch.end();
        batch.setColor(Color.WHITE);
    }

    /** Low over the zone, a flashing warning to brace; once down, word of the touchdown. */
    private void drawWarning(float w, float h, float px, float shown) {
        float brace = smooth((clock - BRACE) / 0.2f) * (1 - smooth((clock - TOUCHDOWN) / 0.15f));
        float landed = smooth((clock - TOUCHDOWN - 0.1f) / 0.25f);
        if (brace <= 0 && landed <= 0) {
            return;
        }
        boolean down = brace <= 0;
        Color colour = new Color(down ? UiTheme.MINT : UiTheme.tokenColor("status.warning"));
        float flash = down ? 1 : (clock - BRACE) % 0.5f < 0.32f ? 1 : 0.3f;
        float alpha = shown * (down ? landed : brace * flash);
        String text = UiTheme.upper(getText(down ? "NewCampaign.landing.touchdown" : "NewCampaign.landing.brace"));
        layout.setText(warningFont, text);
        float padX = 22 * px;
        float padY = 12 * px;
        float boxW = layout.width + padX * 2;
        float boxH = layout.height + padY * 2;
        float left = (w - boxW) / 2;
        float bottom = h * 0.12f;
        float line = Math.max(1, 1.5f * px);
        batch.setColor(0, 0, 0, alpha * 0.35f);
        batch.draw(white, left, bottom, boxW, boxH);
        batch.setColor(colour.r, colour.g, colour.b, alpha);
        batch.draw(white, left, bottom, boxW, line);
        batch.draw(white, left, bottom + boxH - line, boxW, line);
        batch.draw(white, left, bottom, line, boxH);
        batch.draw(white, left + boxW - line, bottom, line, boxH);
        warningFont.setColor(colour.r, colour.g, colour.b, alpha);
        warningFont.draw(batch, text, left + padX, bottom + padY + layout.height);
    }

    private static float ladderY(float km, float bottom, float top) {
        float at = (float) ((Math.log10(MathUtils.clamp(km, 0.5f, 2000)) - Math.log10(0.5)) / (Math.log10(2000)
              - Math.log10(0.5)));
        return MathUtils.lerp(bottom, top, at);
    }

    private static String kilometres(float km) {
        if (km >= 10) {
            return String.format(Locale.ROOT, "%,d", Math.round(km));
        }
        return String.format(Locale.ROOT, "%.1f", Math.max(0, km));
    }

    /** How opaque the fall's own scene is: in after the flare, out as the command post shows. */
    private float sceneAlpha() {
        return smooth((clock - 0.45f) / 0.45f) * (1 - smooth((clock - REVEAL) / (END - REVEAL)));
    }

    /** The plasma sheath round the ship, 0 to 1. */
    private float sheath() {
        return smooth((clock - ENTRY - 0.3f) / 1.3f) * (1 - smooth((clock - ENTRY - 4.9f) / 1.1f));
    }

    /** How hot the heat shield glows: it lags the sheath, and cools after it. */
    private float hullHeat() {
        return smooth((clock - ENTRY - 0.7f) / 1.6f) * (1 - smooth((clock - ENTRY - 5.4f) / 1.5f));
    }

    /** The engines: a low burn closing on the world, cut for the turn, then the landing burn all the way down. */
    private float thrust() {
        if (clock < ENTRY) {
            return 0.32f * smooth((clock - SHIP_TIME[0]) / 0.4f) * (1 - smooth((clock - TURN + 0.5f) / 0.4f));
        }
        if (clock < ZONE) {
            return 0.6f * smooth((clock - ZONE + IGNITION) / 0.8f);
        }
        return (0.85f + 0.15f * smooth((clock - TOUCHDOWN + 2.4f) / 1.5f)) * (1 - smooth((clock - TOUCHDOWN - 0.1f) / 0.6f));
    }

    /** The dust the landing burn raises, and how far it has rolled out from under the ship, in metres. */
    private float dust() {
        return smooth((clock - TOUCHDOWN + 1.4f) / 0.8f) * (1 - smooth((clock - TOUCHDOWN - 0.6f) / 1.4f));
    }

    private float spread() {
        return SHIP_BREADTH / 2 * (1.2f + 4 * smooth((clock - TOUCHDOWN + 1.4f) / 2.6f));
    }

    /** How deep in the cloud deck the camera is, 0 to 1: all the way from over its top to just over its base. */
    private float fog() {
        return smooth((CLOUD_TOP + 1.0f - high) / 1.9f) * smooth((high - CLOUD_BASE + 0.4f) / 0.8f);
    }

    /** How near the camera has come to the deck from over it, 0 to 1: from well over its tops down into it. */
    private float near() {
        return smooth((CLOUD_TOP + 4.4f - high) / 2.8f) * smooth((high - CLOUD_BASE) / 0.4f);
    }

    /**
     * Puts the camera and the ship where the clock has them: the orbit shot, from far out over the world down to a
     * high orbit as the ship slides past; the entry, flying beside the ship as it falls through the atmosphere; the
     * landing, watching from the ground as it burns down onto the zone. The camera shakes in the thick of the entry
     * and as the ship sets down.
     */
    private void aim() {
        if (clock < ENTRY) {
            orbitShot();
        } else if (clock < ZONE) {
            entryShot();
        } else {
            landingShot();
        }
        float shake = 0.007f * sheath() + 0.006f * fog() + 0.0048f * bell(clock, TOUCHDOWN - 0.6f, TOUCHDOWN + 0.8f);
        if (shake > 0) {
            float sx = MathUtils.sin(time * 23.0f) * 0.6f + MathUtils.sin(time * 37.0f + 1.3f) * 0.4f;
            float sy = MathUtils.sin(time * 29.0f + 0.7f) * 0.6f + MathUtils.sin(time * 41.0f + 2.1f) * 0.4f;
            right.set(ahead).crs(up).nor();
            ahead.mulAdd(right, sx * shake).mulAdd(up, sy * shake).nor();
        }
        right.set(ahead).crs(up).nor();
        up.set(right).crs(ahead).nor();
        // The air streams across the picture against the ship's way
        float step = time - driftTime;
        driftTime = time;
        if (step > 0 && step < 0.25f) {
            drift.add(-travel.dot(right) * FLOW * step, -travel.dot(up) * FLOW * step);
        }
        hinge.setZero();
        if (clock < ENTRY) {
            orbitShip();
        }
        shipCamera.viewportWidth = width;
        shipCamera.viewportHeight = height;
        shipCamera.fieldOfView = fov;
        shipCamera.position.setZero();
        shipCamera.direction.set(ahead);
        shipCamera.up.set(up);
        shipCamera.near = 2;
        shipCamera.far = 6000;
        shipCamera.update();
        placeShip();
    }

    private void orbitShot() {
        double arc = Math.toRadians(spline(KEY_TIME, KEY_ARC, clock));
        high = (float) Math.exp(spline(KEY_TIME, KEY_HIGH, clock));
        float pitch = spline(KEY_TIME, KEY_PITCH, clock);
        double radius = ground.radius();
        double half = Math.sin(arc / 2);
        // The camera over the point arc south of the landing zone, kept precise however near the zone it is
        eye.set(0, (float) (high * Math.cos(arc) - 2 * radius * half * half), (float) ((radius + high) * Math.sin(arc)));
        radial.set(0, (float) Math.cos(arc), (float) Math.sin(arc));
        Vector3 toward = new Vector3(0, (float) Math.sin(arc), (float) -Math.cos(arc));
        float cos = MathUtils.cosDeg(pitch);
        float sin = MathUtils.sinDeg(pitch);
        ahead.set(toward).scl(cos).mulAdd(radial, -sin);
        up.set(toward).scl(sin).mulAdd(radial, cos);
        fov = FIELD_OF_VIEW;
    }

    /**
     * In orbit the ship is placed round the camera, closing on the world nose first along its way, its engines
     * driving it on, then turning over across the picture until its base, the heat shield, leads it on.
     */
    private void orbitShip() {
        Vector3 local = new Vector3(SHIP_FROM).lerp(SHIP_TO, spline(SHIP_TIME, SHIP_ALONG, clock));
        shipAt.set(right).scl(local.x).mulAdd(up, local.y).mulAdd(ahead, local.z);
        shipHigh = Math.max(0, high + shipAt.dot(radial) / 1000);
        Vector3 way = new Vector3(SHIP_TO).sub(SHIP_FROM).nor();
        travel.set(right).scl(way.x).mulAdd(up, way.y).mulAdd(ahead, way.z).nor();
        // The nose swings out across the picture and round, about a line square to the way and to that swing
        Vector3 across = new Vector3(right).mulAdd(travel, -right.dot(travel)).nor();
        float turned = MathUtils.PI * smooth((clock - TURN) / TURN_TAKES);
        axis.set(travel).scl(MathUtils.cos(turned)).mulAdd(across, MathUtils.sin(turned)).nor();
        hinge.set(travel).crs(across).nor();
        roll = ORBIT_ROLL;
    }

    /**
     * The camera flies beside the ship as it falls heat shield first, swinging from behind it round to its flank and
     * rising a little over it, the horizon level.
     */
    private void entryShot() {
        double[] at = entryAt(clock);
        double[] next = entryAt(clock + 0.02f);
        double[] last = entryAt(clock - 0.02f);
        travel.set((float) (next[0] - last[0]), (float) (next[1] - last[1]), (float) (next[2] - last[2])).nor();
        double radius = ground.radius();
        Vector3 local = new Vector3((float) at[0], (float) (at[1] + radius), (float) at[2]).nor();
        Vector3 side = new Vector3(travel).crs(local).nor();
        float along = Math.min(1, (clock - ENTRY) / (ZONE - HOLD - ENTRY));
        float swing = MathUtils.degRad * MathUtils.lerp(-50, 20, smooth(along));
        float reach = MathUtils.lerp(200, 165, along);
        shipHigh = (float) Math.exp(spline(ENTRY_TIME, ENTRY_HIGH, clock));
        // Out of the cloud the camera drops nearly to the ship's level, the sky behind it and the ground below
        float under = smooth((CLOUD_BASE - 0.2f - shipHigh) / 1.2f);
        float lift = MathUtils.lerp(MathUtils.lerp(70, 95, along), 20, under);
        Vector3 offset = new Vector3(side).scl(-reach * MathUtils.cos(swing)).mulAdd(travel,
              reach * MathUtils.sin(swing)).mulAdd(local, lift);
        double ex = at[0] + offset.x / 1000.0;
        double ey = at[1] + offset.y / 1000.0;
        double ez = at[2] + offset.z / 1000.0;
        eye.set((float) ex, (float) ey, (float) ez);
        high = (float) (Math.sqrt(ex * ex + (ey + radius) * (ey + radius) + ez * ez) - radius);
        radial.set((float) ex, (float) (ey + radius), (float) ez).nor();
        shipAt.set(offset).scl(-1);
        ahead.set(shipAt).mulAdd(travel, -14).nor();
        up.set(radial);
        fov = FIELD_OF_VIEW;
        // Heat shield first, buffeted in the thick of it
        float buffet = 0.03f * sheath();
        axis.set(travel).scl(-1).mulAdd(side, buffet * MathUtils.sin(time * 7.3f))
              .mulAdd(local, buffet * MathUtils.sin(time * 5.1f + 1.7f)).nor();
        // Out of the cloud it swings upright, its engines under it, for the landing burn
        axis.lerp(local, smooth((CLOUD_BASE - 0.4f - shipHigh) / 2)).nor();
        roll = time * 6;
    }

    /** The ship's place on its way in at {@code when}, in the landing zone's km, kept precise far from the zone. */
    private double[] entryAt(float when) {
        double radius = ground.radius();
        double high = Math.exp(spline(ENTRY_TIME, ENTRY_HIGH, when));
        double theta = spline(ENTRY_TIME, ENTRY_RANGE, when) / radius;
        double half = Math.sin(theta / 2);
        return new double[] { 0, high * Math.cos(theta) - 2 * radius * half * half, (radius + high) * Math.sin(theta) };
    }

    /**
     * Watched from the ground south-west of the zone, the ship burns down out of the sky onto it, leaning back against
     * its way as it brakes; the camera tilts after it and draws in as it nears.
     */
    private void landingShot() {
        float feet = spline(LAND_TIME, LAND_HIGH, clock);
        float east = spline(LAND_TIME, LAND_EAST, clock);
        float south = spline(LAND_TIME, LAND_SOUTH, clock);
        shipKm.set(east, feet + shipLow / 1000, south);
        eye.set(WATCHER).add(0.0015f * MathUtils.sin(time * 0.6f), 0.0008f * MathUtils.sin(time * 0.9f + 1), 0);
        double radius = ground.radius();
        high = (float) (Math.sqrt(eye.x * eye.x + (eye.y + radius) * (eye.y + radius) + eye.z * eye.z) - radius);
        radial.set(eye.x, (float) (eye.y + radius), eye.z).nor();
        shipAt.set(shipKm).sub(eye).scl(1000);
        shipHigh = feet;
        ahead.set(shipAt).mulAdd(radial, -Math.min(feet * 1000 * 0.25f, 60)).nor();
        up.set(radial);
        fov = MathUtils.lerp(13, 28, smooth((clock - ZONE) / (TOUCHDOWN - ZONE)));
        float eastward = (spline(LAND_TIME, LAND_EAST, clock + 0.05f) - spline(LAND_TIME, LAND_EAST, clock - 0.05f)) * 10;
        float southward = (spline(LAND_TIME, LAND_SOUTH, clock + 0.05f) - spline(LAND_TIME, LAND_SOUTH, clock - 0.05f))
              * 10;
        float downward = (spline(LAND_TIME, LAND_HIGH, clock + 0.05f) - spline(LAND_TIME, LAND_HIGH, clock - 0.05f)) * 10;
        travel.set(eastward, downward, southward).nor();
        axis.set(-eastward * 0.45f, 1, -southward * 0.45f).nor();
        // It turns slowly about its axis on the way down, coming to rest as it sets down
        float settle = MathUtils.clamp((clock - TOUCHDOWN + ROLL_SETTLES) / ROLL_SETTLES, 0, 1);
        roll = ROLL_RATE * (Math.min(clock, TOUCHDOWN - ROLL_SETTLES) + ROLL_SETTLES * (settle - settle * settle / 2));
    }

    /**
     * Puts the ship's model where the shot has it, its top along {@link #axis}, its side to {@link #hinge} if there is
     * one, turned {@link #roll} about its top.
     */
    private void placeShip() {
        Vector3 x = new Vector3(!hinge.isZero() ? hinge : Math.abs(axis.x) < 0.9f ? Vector3.X : Vector3.Z);
        x.mulAdd(axis, -x.dot(axis)).nor();
        Vector3 z = new Vector3(x).crs(axis).nor();
        model.idt();
        model.val[Matrix4.M00] = x.x;
        model.val[Matrix4.M10] = x.y;
        model.val[Matrix4.M20] = x.z;
        model.val[Matrix4.M01] = axis.x;
        model.val[Matrix4.M11] = axis.y;
        model.val[Matrix4.M21] = axis.z;
        model.val[Matrix4.M02] = z.x;
        model.val[Matrix4.M12] = z.y;
        model.val[Matrix4.M22] = z.z;
        model.rotate(Vector3.Y, roll);
        model.setTranslation(shipAt);
        turn.set(model);
    }

    /** Works out the noise table the shaders read, a layer at a time, on the GPU. */
    private void bakeNoise() {
        int size = NOISE_CELLS * NOISE_TEXELS;
        noiseTable = Gdx.gl.glGenTexture();
        Gdx.gl.glBindTexture(GL30.GL_TEXTURE_3D, noiseTable);
        Gdx.gl30.glTexImage3D(GL30.GL_TEXTURE_3D, 0, GL30.GL_R16F, size, size, size, 0, GL30.GL_RED, GL20.GL_FLOAT,
              null);
        Gdx.gl.glTexParameteri(GL30.GL_TEXTURE_3D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR);
        Gdx.gl.glTexParameteri(GL30.GL_TEXTURE_3D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR);
        Gdx.gl.glTexParameteri(GL30.GL_TEXTURE_3D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_REPEAT);
        Gdx.gl.glTexParameteri(GL30.GL_TEXTURE_3D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_REPEAT);
        Gdx.gl.glTexParameteri(GL30.GL_TEXTURE_3D, GL30.GL_TEXTURE_WRAP_R, GL20.GL_REPEAT);
        Gdx.gl.glBindTexture(GL30.GL_TEXTURE_3D, 0);
        ShaderProgram baker = HoloTableView.compile(SCREEN_VERTEX, BAKE_FRAGMENT);
        int target = Gdx.gl.glGenFramebuffer();
        Gdx.gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, target);
        Gdx.gl.glViewport(0, 0, size, size);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        baker.bind();
        for (int layer = 0; layer < size; layer++) {
            Gdx.gl30.glFramebufferTextureLayer(GL20.GL_FRAMEBUFFER, GL20.GL_COLOR_ATTACHMENT0, noiseTable, 0, layer);
            baker.setUniformf("u_layer", layer);
            screen.render(baker, GL20.GL_TRIANGLES);
        }
        FrameBuffer.unbind();
        Gdx.gl.glDeleteFramebuffer(target);
        baker.dispose();
    }

    /** Bakes the cloud deck over this world, a level at a time, on the GPU, and its mipmaps for reading it from afar. */
    private void bakeClouds() {
        cloudTable = Gdx.gl.glGenTexture();
        Gdx.gl.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, cloudTable);
        Gdx.gl30.glTexImage3D(GL30.GL_TEXTURE_2D_ARRAY, 0, GL30.GL_RG16F, CLOUD_TEXELS, CLOUD_TEXELS, CLOUD_LAYERS, 0,
              GL30.GL_RG, GL20.GL_FLOAT, null);
        Gdx.gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR_MIPMAP_LINEAR);
        Gdx.gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR);
        Gdx.gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
        Gdx.gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
        ShaderProgram baker = HoloTableView.compile(SCREEN_VERTEX, CLOUD_BAKE_FRAGMENT);
        int target = Gdx.gl.glGenFramebuffer();
        Gdx.gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, target);
        Gdx.gl.glViewport(0, 0, CLOUD_TEXELS, CLOUD_TEXELS);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        baker.bind();
        bindNoise(baker);
        set(baker, "u_radius", ground.radius());
        set(baker, "u_baking", 1);
        setWorld(baker);
        for (int layer = 0; layer < CLOUD_LAYERS; layer++) {
            Gdx.gl30.glFramebufferTextureLayer(GL20.GL_FRAMEBUFFER, GL20.GL_COLOR_ATTACHMENT0, cloudTable, 0, layer);
            baker.setUniformf("u_layer", layer);
            screen.render(baker, GL20.GL_TRIANGLES);
        }
        FrameBuffer.unbind();
        Gdx.gl.glDeleteFramebuffer(target);
        baker.dispose();
        Gdx.gl.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, cloudTable);
        Gdx.gl.glGenerateMipmap(GL30.GL_TEXTURE_2D_ARRAY);
        Gdx.gl.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, 0);
    }

    /** The world's seed and its seas, which the world and its clouds are worked out from. */
    private void setWorld(ShaderProgram shader) {
        long seed = ground.seed();
        set(shader, "u_seed", (seed & 0xFF) / 2.7f, ((seed >> 8) & 0xFF) / 2.7f, ((seed >> 16) & 0xFF) / 2.7f);
        set(shader, "u_water", MathUtils.clamp(ground.water() / 100, 0, 1));
    }

    /** Binds the noise table for {@code shader} to read. */
    private void bindNoise(ShaderProgram shader) {
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0 + NOISE_UNIT);
        Gdx.gl.glBindTexture(GL30.GL_TEXTURE_3D, noiseTable);
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0);
        if (shader.hasUniform("u_noise")) {
            shader.setUniformi("u_noise", NOISE_UNIT);
        }
    }

    @Override
    public void dispose() {
        if (noiseTable != 0) {
            Gdx.gl.glDeleteTexture(noiseTable);
            noiseTable = 0;
        }
        if (cloudTable != 0) {
            Gdx.gl.glDeleteTexture(cloudTable);
            cloudTable = 0;
        }
        for (Disposable disposable : new Disposable[] { worldShader, shipShader, airShader, composeShader, airBuffer, flareShader, veilShader,
                                                        screen,
                                                        ship, batch, white, captionFont, nameFont, readoutFont,
                                                        tickFont, warningFont }) {
            if (disposable != null) {
                disposable.dispose();
            }
        }
    }

    /** {@code values} at {@code x} along the monotone cubic through them at {@code times}, held past either end. */
    static float spline(float[] times, float[] values, float x) {
        int last = times.length - 1;
        if (x <= times[0]) {
            return values[0];
        }
        if (x >= times[last]) {
            return values[last];
        }
        int i = 0;
        while (x > times[i + 1]) {
            i++;
        }
        float span = times[i + 1] - times[i];
        float s = (x - times[i]) / span;
        float m0 = slope(times, values, i) * span;
        float m1 = slope(times, values, i + 1) * span;
        float s2 = s * s;
        float s3 = s2 * s;
        return (2 * s3 - 3 * s2 + 1) * values[i] + (s3 - 2 * s2 + s) * m0 + (-2 * s3 + 3 * s2) * values[i + 1]
              + (s3 - s2) * m1;
    }

    /** The slope at key {@code i}: flat at the ends and where the values turn, never overshooting between keys. */
    private static float slope(float[] times, float[] values, int i) {
        if (i == 0 || i == times.length - 1) {
            return 0;
        }
        float before = (values[i] - values[i - 1]) / (times[i] - times[i - 1]);
        float after = (values[i + 1] - values[i]) / (times[i + 1] - times[i]);
        if (before * after <= 0) {
            return 0;
        }
        return 3 * (times[i + 1] - times[i - 1]) / ((2 * times[i + 1] - times[i] - times[i - 1]) / before
              + (times[i + 1] + times[i] - 2 * times[i - 1]) / after);
    }

    private static float[] logs(float... values) {
        float[] logs = new float[values.length];
        for (int i = 0; i < values.length; i++) {
            logs[i] = (float) Math.log(values[i]);
        }
        return logs;
    }

    private static float bell(float x, float from, float to) {
        return smooth((x - from) / ((to - from) * 0.3f)) * (1 - smooth((x - from - (to - from) * 0.7f)
              / ((to - from) * 0.3f)));
    }

    private static float smooth(float x) {
        return Interpolation.smooth.apply(MathUtils.clamp(x, 0, 1));
    }

    private static void set(ShaderProgram shader, String name, float... values) {
        if (!shader.hasUniform(name)) {
            return;
        }
        switch (values.length) {
            case 1 -> shader.setUniformf(name, values[0]);
            case 2 -> shader.setUniformf(name, values[0], values[1]);
            case 3 -> shader.setUniformf(name, values[0], values[1], values[2]);
            default -> shader.setUniformf(name, values[0], values[1], values[2], values[3]);
        }
    }

    /** The ground of the world {@code name}. */
    static Ground ground(String name, @Nullable Double gravity, @Nullable Integer water, @Nullable Integer heat,
          long people, String id) {
        float radius = 6371f * (float) MathUtils.clamp(gravity == null ? 1 : gravity, 0.4, 1.6);
        return new Ground(name, radius, water == null ? 60 : water, heat == null ? 15 : heat, people > 50_000_000L,
              id.hashCode() * 2_654_435_761L);
    }

}
