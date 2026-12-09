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
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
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
 * high orbit, where the company's DropShip slides past it and burns for the descent. The ship falls into the
 * atmosphere wrapped in plasma, the camera shaking behind it, breaks through the clouds over the landing zone, whose hex
 * grid locks onto the ground under it as it burns to land; then the command post shows from under it all.
 *
 * <p>The world is drawn whole in one pass, ray traced from the camera: noise continents and seas coloured by its
 * water and temperature, clouds, an atmosphere glowing at its rim, city lights on its night side, its detail following
 * the camera down from orbit to a kilometre over the ground. Its space is the landing zone's, in kilometres: x east,
 * y up, the world's centre a radius under the origin. The DropShip is drawn in its own space, in metres round the
 * camera, so neither loses precision.</p>
 *
 * <p>The campaign is built while the world is first seen whole, its name up: should it not be {@link #advance ready},
 * the fall slows to all but a stop past {@link #LOCK}, before the ship comes into view, so the rest plays through over
 * the command post without a stop.</p>
 */
final class Planetfall implements Disposable {
    private static final MMLogger LOGGER = MMLogger.create(Planetfall.class);

    /** What the world looks like: its name, radius in km, water in percent, mean temperature and whether it's lit. */
    record Ground(String name, float radius, float water, float temperature, boolean lit, long seed) { }

    static final Path SHIP = Path.of("data", "models", "hq", "dropship.glb");
    /** The DropShip's breadth in metres, whatever units its model was built in. */
    private static final float SHIP_BREADTH = 66;

    /** When the fall must wait for the campaign: past here it only sinks, ever slower, until it is ready. */
    private static final float LOCK = 1.2f;
    private static final float WAIT_LIMIT = 1.5f;
    private static final float WAIT_RATE = 2;
    private static final float PACE_RATE = 6;
    private static final float SETTLED = 0.25f;
    /** When the ship meets the atmosphere, and when the landing zone takes the screen. */
    private static final float ENTRY = 3.95f;
    private static final float ZONE = 8.0f;
    /** When the command post starts to show, and when the fall is over. */
    private static final float REVEAL = 10.9f;
    private static final float END = 11.9f;
    private static final float FIELD_OF_VIEW = 40;
    /** The cloud deck's height in km. */
    private static final float CLOUDS = 8;

    /** The camera's path: clock, degrees from the landing zone, log altitude in km and pitch below level. */
    private static final float[] KEY_TIME = { 0, 0.9f, 1.8f, 2.8f, 3.8f, 5.4f, 6.9f, 8.0f, 8.9f, 9.8f, 10.8f, 11.9f };
    private static final float[] KEY_ARC = { 30, 27, 22, 18, 15.5f, 8, 2.4f, 0.5f, 0.08f, 0, 0, 0 };
    private static final float[] KEY_HIGH = logs(26000, 16000, 5000, 1300, 480, 160, 48, 15, 5.5f, 2, 1.25f, 1);
    private static final float[] KEY_PITCH = { 90, 86, 66, 40, 27, 33, 50, 70, 86, 90, 90, 90 };
    /** The ship's place round the camera, in metres to its right, above it and ahead of it. */
    private static final float[] SHIP_TIME = { 1.6f, 2.0f, 2.9f, 3.8f, 5.4f, 6.9f, 8.0f, 8.9f, 9.8f, 10.8f, 11.9f };
    private static final float[] SHIP_X = { 170, 90, 26, 10, 4, 0, 0, 0, 0, 0, 0 };
    private static final float[] SHIP_Y = { -120, -66, -32, -24, -20, -16, -10, -4, 0, 0, 0 };
    private static final float[] SHIP_Z = { 10, 60, 170, 210, 225, 235, 270, 420, 760, 1000, 992 };

    private static final Vector3 SUN = new Vector3(-0.8f, 0.45f, -0.4f).nor();

    private static final String SCREEN_VERTEX = """
          #version 330 core
          in vec3 a_position;
          out vec2 v_device;
          void main() {
              v_device = a_position.xy;
              gl_Position = vec4(a_position.xy, 0.0, 1.0);
          }
          """;

    /** The world and the space round it, ray traced from the camera; then the fall's own light over them. */
    private static final String WORLD_FRAGMENT = """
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
          uniform float u_streaks;
          uniform float u_glow;
          uniform vec2 u_focus;
          uniform float u_grid;
          uniform float u_front;
          uniform float u_ring;
          out vec4 fragColor;

          const float CLOUDS = 8.0;
          const mat3 TURN = mat3(0.00, 0.80, 0.60, -0.80, 0.36, -0.48, -0.60, -0.48, 0.64);
          const vec3 SKY = vec3(0.28, 0.52, 1.0);
          const vec3 GREEN = vec3(0.22, 1.0, 0.5);
          const vec3 AMBER = vec3(1.0, 0.72, 0.3);

          float hash(vec3 p) {
              p = fract(p * 0.1031);
              p += dot(p, p.zyx + 31.32);
              return fract((p.x + p.y) * p.z);
          }

          float noise(vec3 x) {
              vec3 i = floor(x);
              vec3 f = fract(x);
              f = f * f * (3.0 - 2.0 * f);
              return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x),
                             mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
                         mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x),
                             mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
          }

          // Noise in octaves from waves of big km down to those a pixel of foot km still shows, the rest at their mean
          float fbm(vec3 km, float big, float foot, int most, vec3 seed) {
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
                  float shown = smoothstep(foot * 1.2, foot * 3.0, wave);
                  if (shown <= 0.0) {
                      break;
                  }
                  sum += amp * mix(0.5, noise(q + seed), shown);
                  used += amp;
                  amp *= 0.5;
                  wave *= 0.5;
                  q = TURN * q * 2.0;
              }
              return (sum + 0.5 * (total - used)) / total;
          }

          float height(vec3 at, float foot) {
              float h = fbm(at, 3200.0, foot, 22, u_seed);
              // The landing zone stands on low plains a little above the sea
              float sea = mix(0.36, 0.66, u_water);
              return mix(h, sea + 0.05 + (h - 0.5) * 0.14, exp(-dot(at, at) / (700.0 * 700.0)));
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
              float line = 1.0 - smoothstep(0.4 * w, 1.4 * w, 0.8660254 - d);
              float away = length(p);
              float locked = 1.0 - smoothstep(u_front - 40.0, u_front, away);
              float front = exp(-pow((away - u_front) / 30.0, 2.0));
              float edge = 1.0 - smoothstep(520.0, 760.0, away);
              vec3 colour = GREEN * (line * (0.45 * locked + 1.1 * front) + front * 0.04) * edge * u_grid;
              float pulse = fract(u_time * 0.6);
              float ring = exp(-pow((away - 66.0) / max(w * size, 1.2), 2.0))
                    + 0.6 * (1.0 - pulse) * exp(-pow((away - 66.0 * (1.0 + pulse * 1.6)) / max(w * size, 1.5), 2.0));
              return colour + AMBER * ring * u_ring;
          }

          vec3 ground(vec3 at, vec3 n, vec3 ray, float foot, float t) {
              float h = height(at, foot);
              float sea = mix(0.36, 0.66, u_water);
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
                  vec3 grass = vec3(0.12, 0.17, 0.06);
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
                  float woods = smoothstep(0.02, 0.08, cover + (wet - 0.5) * 0.6) * clearing;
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
              float light = dot(n, u_sun);
              float day = smoothstep(-0.06, 0.2, light);
              // Hills lit from the sun's side: the height a little toward it against the height here
              vec3 toward = normalize(u_sun - n * light);
              float nudge = max(foot * 2.0, 0.004);
              float slope = (height(at + toward * nudge, foot) - h) / nudge;
              float shade = water > 0.5 ? 1.0 : clamp(1.0 + slope * 150.0, 0.4, 1.6);
              vec3 lit = colour * (max(light, 0.0) * 1.6 * shade + 0.015);
              if (water > 0.5) {
                  float glint = pow(max(dot(reflect(ray, n), u_sun), 0.0), 180.0);
                  lit += vec3(1.0, 0.92, 0.75) * glint * 1.4 * day;
              }
              if (u_lit > 0.0 && water < 0.5) {
                  float cities = smoothstep(0.8, 0.95, noise(at / 35.0 + u_seed * 3.0))
                        * smoothstep(0.55, 0.75, noise(at / 300.0 + u_seed));
                  lit += vec3(1.0, 0.62, 0.28) * cities * (1.0 - day) * 0.9 * u_lit;
              }
              return lit;
          }

          void main() {
              vec3 ray = normalize(u_ahead + u_right * v_device.x * u_lens.x + u_up * v_device.y * u_lens.y);
              vec3 centre = vec3(0.0, -u_radius, 0.0);
              vec3 oc = u_eye - centre;
              float b = dot(oc, ray);
              float c = u_high * (2.0 * u_radius + u_high);
              float disc = b * b - c;
              vec3 colour = vec3(0.0);
              float glowAt = 0.0;
              bool hit = disc > 0.0 && -b - sqrt(disc) > 0.0;
              if (hit) {
                  float t = -b - sqrt(disc);
                  vec3 at = u_eye + ray * t;
                  vec3 n = normalize(at - centre);
                  float mu = max(dot(n, -ray), 0.02);
                  float foot = max(t * u_pixel / mu, 0.0006);
                  colour = ground(at, n, ray, foot, t);
                  if (u_grid > 0.0 || u_ring > 0.0) {
                      colour += grid(at.xz * 1000.0);
                  }
                  if (u_high > CLOUDS) {
                      float tc = -b - sqrt(max(b * b - (u_high - CLOUDS) * (2.0 * u_radius + u_high + CLOUDS), 0.0));
                      vec3 cat = u_eye + ray * tc;
                      float cloudFoot = max(tc * u_pixel / mu, 0.0006);
                      float cover = mix(0.62, 0.48, u_water);
                      float cloud = fbm(cat + vec3(u_time * 0.4, 0.0, 0.0), 1400.0, cloudFoot, 9, u_seed.yzx + 5.0);
                      float dense = smoothstep(cover, cover + 0.2, cloud) * 0.92;
                      float sunOn = max(dot(n, u_sun), 0.0);
                      colour = mix(colour, vec3(0.9, 0.92, 0.95) * (sunOn * 1.5 + 0.02), dense);
                  }
                  float column = clamp(u_high / 90.0, 0.0, 1.0);
                  float haze = 1.0 - exp(-0.22 * column / mu);
                  float sunOn = smoothstep(-0.25, 0.4, dot(n, u_sun));
                  colour = mix(colour, SKY * 0.7 * sunOn, haze);
                  glowAt = (1.0 - mu) * (1.0 - mu);
                  colour += SKY * pow(1.0 - mu, 6.0) * 0.5 * sunOn * column;
              } else {
                  float tc = max(-b, 0.0);
                  float miss = sqrt(max(dot(oc, oc) - tc * tc, 0.0)) - u_radius;
                  vec3 closest = normalize(oc + ray * tc);
                  float sunOn = smoothstep(-0.35, 0.35, dot(closest, u_sun));
                  float rim = exp(-max(miss, 0.0) / 55.0);
                  vec3 dusk = mix(vec3(1.0, 0.45, 0.2), SKY, smoothstep(-0.1, 0.35, dot(closest, u_sun)));
                  colour = dusk * rim * 1.1 * sunOn;
                  vec3 cell = ray * 420.0;
                  vec3 f = fract(cell) - 0.5;
                  float star = step(0.993, hash(floor(cell) + 7.0)) * exp(-dot(f, f) * 30.0);
                  colour += vec3(0.85, 0.9, 1.0) * star * hash(floor(cell) + 3.0) * (1.0 - rim);
                  float s = max(dot(ray, u_sun), 0.0);
                  colour += vec3(1.0, 0.95, 0.85) * (pow(s, 3000.0) * 12.0 + pow(s, 60.0) * 0.12);
              }
              // The plasma streaming past the camera from round the ship, and the heat at the screen's edges
              if (u_streaks > 0.0) {
                  vec2 from = (v_device - u_focus) * vec2(u_lens.x / u_lens.y, 1.0);
                  float angle = atan(from.y, from.x);
                  float lane = floor(angle * 46.0);
                  float speed = 1.6 + hash(vec3(lane, 1.0, 2.0)) * 2.4;
                  float r = length(from);
                  float dash = fract(r * 0.9 - u_time * speed + hash(vec3(lane, 4.0, 1.0)));
                  float across = abs(fract(angle * 46.0) - 0.5);
                  float streak = smoothstep(0.9, 1.0, dash) * smoothstep(0.26, 0.0, across)
                        * smoothstep(0.12, 0.6, r) * step(0.62, hash(vec3(lane, 9.0, u_seed.x)));
                  vec3 plasma = mix(vec3(1.0, 0.42, 0.12), vec3(1.0, 0.86, 0.66), dash);
                  colour += plasma * streak * u_streaks * 0.8;
                  float edge = smoothstep(0.55, 1.45, length(v_device));
                  colour += vec3(1.0, 0.38, 0.1) * edge * u_streaks * 0.35;
                  colour += vec3(1.0, 0.5, 0.2) * exp(-r * 3.5) * u_streaks * 0.25;
              }
              colour += vec3(1.0, 0.55, 0.25) * u_glow * exp(-length((v_device - u_focus)
                    * vec2(u_lens.x / u_lens.y, 1.0)) * 7.0);
              if (u_fog > 0.0) {
                  float wisps = noise(vec3(v_device * 3.0, u_time * 0.7)) * 0.6 + 0.4;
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
          out vec3 v_local;
          out vec3 v_normal;
          out vec3 v_world;
          out vec2 v_uv;
          void main() {
              v_local = (a_position - u_middle) * u_scale;
              v_uv = a_texCoord0;
              vec4 world = u_model * vec4(v_local, 1.0);
              v_world = world.xyz;
              v_normal = normalize(u_turn * a_normal);
              gl_Position = u_projView * world;
          }
          """;

    /** The DropShip: its painted plates in the sun and the world's light, plasma and engines below it. */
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
          uniform vec3 u_bounce;
          uniform float u_plasma;
          uniform float u_engine;
          uniform float u_fog;
          uniform float u_alpha;
          uniform float u_time;
          uniform float u_low;
          out vec4 fragColor;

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
              vec3 albedo = pow(texture(u_base, v_uv).rgb * u_baseFactor.rgb, vec3(2.2));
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
              float around = atan(v_local.z, v_local.x) * 3.0;
              float heat = smoothstep(-0.25, 0.85, dot(n, -u_axis));
              float flicker = 0.85 + 0.15 * sin(u_time * 31.0 + v_local.y * 0.7 + around * 2.0);
              vec3 plasma = mix(vec3(1.0, 0.3, 0.06), vec3(1.0, 0.82, 0.55), heat * heat);
              colour += plasma * u_plasma * (heat * 1.6 + rim * 1.2) * flicker;
              float base = 1.0 - smoothstep(u_low, u_low + 9.0, v_local.y);
              colour += vec3(1.0, 0.7, 0.4) * base * u_engine * (0.6 + 0.4 * below);
              colour = mix(colour, vec3(0.65, 0.68, 0.7), u_fog);
              colour = colour / (1.0 + colour * 0.35);
              colour = pow(max(colour, 0.0), vec3(1.0 / 2.2));
              fragColor = vec4(colour, u_alpha);
          }
          """;

    private static final String GLOW_VERTEX = """
          #version 330 core
          in vec3 a_position;
          uniform mat4 u_projView;
          uniform vec3 u_centre;
          uniform vec3 u_right;
          uniform vec3 u_up;
          uniform vec2 u_size;
          out vec2 v_at;
          void main() {
              v_at = a_position.xy;
              vec3 p = u_centre + u_right * a_position.x * u_size.x + u_up * a_position.y * u_size.y;
              gl_Position = u_projView * vec4(p, 1.0);
          }
          """;

    /** A soft glow about the ship: the plasma's bow under it, or its engines' fire. */
    private static final String GLOW_FRAGMENT = """
          #version 330 core
          in vec2 v_at;
          uniform vec3 u_colour;
          uniform float u_power;
          uniform float u_time;
          out vec4 fragColor;
          void main() {
              float r = length(v_at);
              float flicker = 0.9 + 0.1 * sin(u_time * 43.0 + atan(v_at.y, v_at.x) * 5.0);
              float glow = exp(-r * r * 4.0) * flicker + exp(-r * 9.0) * 0.6;
              fragColor = vec4(u_colour * glow * u_power, 1.0);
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

    private final Matrix4 model = new Matrix4();
    private final Matrix3 turn = new Matrix3();
    private ShaderProgram worldShader;
    private ShaderProgram shipShader;
    private ShaderProgram glowShader;
    private ShaderProgram flareShader;
    private Mesh screen;
    private @Nullable GlbProp ship;
    private SpriteBatch batch;
    private Texture white;
    private BitmapFont captionFont;
    private BitmapFont nameFont;
    private BitmapFont readoutFont;
    private BitmapFont tickFont;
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
    private boolean hurried;
    private float pace;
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

    void create() {
        worldShader = HoloTableView.compile(SCREEN_VERTEX, WORLD_FRAGMENT);
        shipShader = HoloTableView.compile(SHIP_VERTEX, SHIP_FRAGMENT);
        glowShader = HoloTableView.compile(GLOW_VERTEX, GLOW_FRAGMENT);
        flareShader = HoloTableView.compile(SCREEN_VERTEX, FLARE_FRAGMENT);
        screen = new Mesh(true, 4, 6, VertexAttribute.Position());
        screen.setVertices(new float[] { -1, -1, 0, 1, -1, 0, 1, 1, 0, -1, 1, 0 });
        screen.setIndices(new short[] { 0, 1, 2, 2, 3, 0 });
        try {
            ship = GlbProp.load(shipRead.join());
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
        String characters = FreeTypeFontGenerator.DEFAULT_CHARS + name;
        captionFont = font(UiTheme.CONDENSED_SEMIBOLD, 12 * px, 0.16f, characters);
        nameFont = font(UiTheme.CONDENSED_BOLD, 46 * px, 0.04f, characters);
        readoutFont = font(UiTheme.CONDENSED_SEMIBOLD, 17 * px, 0.08f, characters);
        tickFont = font(UiTheme.CONDENSED_MEDIUM, 10.5f * px, 0.08f, characters);
        resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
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
        hurried = false;
        pace = 1;
        frames.start();
    }

    /** Ends the fall as soon as it may, the command post showing. */
    void skip() {
        if (heading > 0) {
            clock = Math.max(clock, LOCK);
            pace = 0;
            hurried = true;
        }
    }

    boolean active() {
        return heading != 0;
    }

    /**
     * Whether the fall has gone as far as it goes without the campaign: the screen under it covered and the fall all
     * but still, so it can go on over another screen without a hitch showing.
     */
    boolean locked() {
        return heading > 0 && clock >= LOCK && pace <= SETTLED;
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

    /**
     * Moves the fall {@code delta} seconds on; it slows to all but a stop in orbit until the campaign it lands in is
     * {@code ready}, then goes on.
     */
    void advance(float delta, boolean ready) {
        if (heading == 0) {
            return;
        }
        time += delta;
        frames.frame(Gdx.graphics.getDeltaTime(), clock);
        float wanted = ready ? 1 : hurried ? 0 : MathUtils.clamp((WAIT_LIMIT - clock) * WAIT_RATE, 0, 1);
        pace += (wanted - pace) * (1 - (float) Math.exp(-delta * PACE_RATE));
        clock += delta * pace;
        if (!ready) {
            clock = Math.min(clock, WAIT_LIMIT);
        }
        if (ready && hurried) {
            clock = Math.max(clock, REVEAL);
            pace = 1;
            hurried = false;
        }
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
        if (shipShows) {
            placeShip();
        }
        if (alpha > 0) {
            drawWorld(alpha, shipShows);
        }
        if (shipShows && alpha > 0) {
            drawShip(alpha);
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

    private void drawWorld(float alpha, boolean shipShows) {
        float aspect = width / Math.max(1, height);
        float lensY = MathUtils.tanDeg(FIELD_OF_VIEW / 2);
        float plasma = plasma();
        float fog = (float) Math.exp(-Math.pow((high - CLOUDS) / 1.4f, 2));
        Vector2 at = new Vector2();
        if (shipShows) {
            Vector3 projected = shipCamera.project(new Vector3(shipAt), 0, 0, width, height);
            at.set(projected.x / width * 2 - 1, projected.y / height * 2 - 1);
        }
        worldShader.bind();
        set(worldShader, "u_eye", eye.x, eye.y, eye.z);
        set(worldShader, "u_right", right.x, right.y, right.z);
        set(worldShader, "u_up", up.x, up.y, up.z);
        set(worldShader, "u_ahead", ahead.x, ahead.y, ahead.z);
        set(worldShader, "u_lens", lensY * aspect, lensY);
        set(worldShader, "u_pixel", 2 * lensY / Math.max(1, Gdx.graphics.getBackBufferHeight()));
        set(worldShader, "u_high", high);
        set(worldShader, "u_radius", ground.radius());
        set(worldShader, "u_sun", SUN.x, SUN.y, SUN.z);
        long seed = ground.seed();
        set(worldShader, "u_seed", (seed & 0xFF) / 2.7f, ((seed >> 8) & 0xFF) / 2.7f, ((seed >> 16) & 0xFF) / 2.7f);
        set(worldShader, "u_water", MathUtils.clamp(ground.water() / 100, 0, 1));
        set(worldShader, "u_heat", ground.temperature());
        set(worldShader, "u_lit", ground.lit() ? 1 : 0);
        set(worldShader, "u_time", time);
        set(worldShader, "u_alpha", alpha);
        set(worldShader, "u_fog", fog);
        set(worldShader, "u_streaks", plasma * smooth((clock - 4.7f) / 0.8f));
        set(worldShader, "u_glow", plasma * 0.6f);
        set(worldShader, "u_focus", at.x, at.y);
        set(worldShader, "u_grid", smooth((clock - 9.1f) / 0.4f));
        set(worldShader, "u_front", Math.max(0, (clock - 9.2f) * 640));
        set(worldShader, "u_ring", smooth((clock - 8.9f) / 0.5f));
        screen.render(worldShader, GL20.GL_TRIANGLES);
    }

    private void drawShip(float alpha) {
        GlbProp drawn = ship;
        if (drawn == null) {
            return;
        }
        float fog = (float) Math.exp(-Math.pow((high - CLOUDS) / 1.4f, 2)) * 0.8f;
        float plasma = plasma();
        float engine = 0.7f * bell(clock, 2.55f, 3.45f) + smooth((clock - 8.3f) / 0.7f);
        Vector3 middle = new Vector3(drawn.min()).add(drawn.max()).scl(0.5f);
        float shipScale = SHIP_BREADTH / Math.max(1e-3f, drawn.max().x - drawn.min().x);
        Gdx.gl.glDepthMask(true);
        Gdx.gl.glClear(GL20.GL_DEPTH_BUFFER_BIT);
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        shipShader.bind();
        shipShader.setUniformMatrix("u_projView", shipCamera.combined);
        shipShader.setUniformMatrix("u_model", model);
        shipShader.setUniformMatrix("u_turn", turn);
        set(shipShader, "u_middle", middle.x, middle.y, middle.z);
        set(shipShader, "u_scale", shipScale);
        set(shipShader, "u_sun", SUN.x, SUN.y, SUN.z);
        set(shipShader, "u_axis", radial.x, radial.y, radial.z);
        set(shipShader, "u_bounce", 0.05f, 0.08f, 0.12f);
        set(shipShader, "u_plasma", plasma);
        set(shipShader, "u_engine", engine);
        set(shipShader, "u_fog", fog);
        set(shipShader, "u_alpha", alpha);
        set(shipShader, "u_time", time);
        set(shipShader, "u_low", (drawn.min().y - middle.y) * shipScale);
        drawn.draw(shipShader, Map.of());
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0);
        Gdx.gl.glDepthMask(false);
        Gdx.gl.glBlendFuncSeparate(GL20.GL_ONE, GL20.GL_ONE, GL20.GL_ZERO, GL20.GL_ONE);
        float size = SHIP_BREADTH;
        if (plasma > 0) {
            glow(new Vector3(radial).scl(-size * 0.42f).add(shipAt), size * 1.05f, size * 0.8f,
                  new Vector3(1.0f, 0.5f, 0.2f), plasma * alpha * (1 - fog));
        }
        if (engine > 0) {
            glow(new Vector3(radial).scl(-size * 0.55f).add(shipAt), size * 0.75f, size * 0.75f,
                  new Vector3(1.0f, 0.72f, 0.45f), engine * alpha * (1 - fog));
        }
        Gdx.gl.glBlendFuncSeparate(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, GL20.GL_ZERO, GL20.GL_ONE);
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
    }

    private void glow(Vector3 centre, float across, float tall, Vector3 colour, float power) {
        glowShader.bind();
        glowShader.setUniformMatrix("u_projView", shipCamera.combined);
        set(glowShader, "u_centre", centre.x, centre.y, centre.z);
        set(glowShader, "u_right", right.x, right.y, right.z);
        set(glowShader, "u_up", up.x, up.y, up.z);
        set(glowShader, "u_size", across, tall);
        set(glowShader, "u_colour", colour.x, colour.y, colour.z);
        set(glowShader, "u_power", power);
        set(glowShader, "u_time", time);
        screen.render(glowShader, GL20.GL_TRIANGLES);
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
        Color muted = new Color(UiTheme.MUTED);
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
        captionFont.setColor(mint.r, mint.g, mint.b, stageShown);
        captionFont.draw(batch, UiTheme.upper(stage), x, nameTop + 14 * px + captionFont.getCapHeight());

        // The ladder: altitudes on a log scale up the right-hand side, the ship's marked on it
        float ladderX = w - 64 * px;
        float bottom = h * 0.3f;
        float top = h * 0.7f;
        batch.setColor(muted.r, muted.g, muted.b, shown * 0.5f);
        batch.draw(white, ladderX, bottom, Math.max(1, px), top - bottom);
        for (float tick : new float[] { 1, 10, 100, 1000 }) {
            float ty = ladderY(tick, bottom, top);
            batch.setColor(muted.r, muted.g, muted.b, shown * 0.7f);
            batch.draw(white, ladderX - 8 * px, ty, 8 * px, Math.max(1, px));
            tickFont.setColor(muted.r, muted.g, muted.b, shown * 0.8f);
            String label = String.format(Locale.ROOT, "%,d", (int) tick);
            layout.setText(tickFont, label);
            tickFont.draw(batch, label, ladderX - 14 * px - layout.width, ty + layout.height / 2);
        }
        for (float minor : new float[] { 2, 5, 20, 50, 200, 500 }) {
            batch.setColor(muted.r, muted.g, muted.b, shown * 0.4f);
            batch.draw(white, ladderX - 4 * px, ladderY(minor, bottom, top), 4 * px, Math.max(1, px));
        }
        float my = ladderY(falling, bottom, top);
        batch.setColor(mint.r, mint.g, mint.b, shown);
        batch.draw(white, ladderX - 2 * px, my - px, 14 * px, 2 * px);
        batch.draw(white, ladderX + 12 * px, my - 5 * px, 2 * px, 10 * px);
        batch.end();
        batch.setColor(Color.WHITE);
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

    private float plasma() {
        return smooth((clock - 4.3f) / 1.0f) * (1 - smooth((clock - 7.3f) / 0.9f));
    }

    /**
     * Puts the camera on its path: from far out over the world down to a high orbit, behind the ship down through the
     * atmosphere, then straight down over the landing zone; shaking in the thick of the entry.
     */
    private void aim() {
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
        float shake = 0.011f * bell(clock, 4.9f, 7.6f) + 0.004f * (float) Math.exp(-Math.pow((high - CLOUDS) / 1.5f,
              2));
        if (shake > 0) {
            float sx = MathUtils.sin(time * 23.0f) * 0.6f + MathUtils.sin(time * 37.0f + 1.3f) * 0.4f;
            float sy = MathUtils.sin(time * 29.0f + 0.7f) * 0.6f + MathUtils.sin(time * 41.0f + 2.1f) * 0.4f;
            right.set(ahead).crs(up).nor();
            ahead.mulAdd(right, sx * shake).mulAdd(up, sy * shake).nor();
        }
        right.set(ahead).crs(up).nor();
        up.set(right).crs(ahead).nor();
        shipCamera.viewportWidth = width;
        shipCamera.viewportHeight = height;
        shipCamera.position.setZero();
        shipCamera.direction.set(ahead);
        shipCamera.up.set(up);
        shipCamera.near = 2;
        shipCamera.far = 6000;
        shipCamera.update();
    }

    /** Places the ship round the camera, its base to the world and turning slowly about its axis. */
    private void placeShip() {
        float x = spline(SHIP_TIME, SHIP_X, clock);
        float y = spline(SHIP_TIME, SHIP_Y, clock);
        float z = spline(SHIP_TIME, SHIP_Z, clock);
        shipAt.set(right).scl(x).mulAdd(up, y).mulAdd(ahead, z);
        shipHigh = Math.max(0, high + shipAt.dot(radial) / 1000);
        Vector3 east = new Vector3(1, 0, 0);
        Vector3 north = new Vector3(radial).crs(east).nor();
        model.idt();
        model.val[Matrix4.M00] = east.x;
        model.val[Matrix4.M10] = east.y;
        model.val[Matrix4.M20] = east.z;
        model.val[Matrix4.M01] = radial.x;
        model.val[Matrix4.M11] = radial.y;
        model.val[Matrix4.M21] = radial.z;
        model.val[Matrix4.M02] = -north.x;
        model.val[Matrix4.M12] = -north.y;
        model.val[Matrix4.M22] = -north.z;
        model.rotate(Vector3.Y, time * 4);
        model.setTranslation(shipAt);
        turn.set(model);
    }

    @Override
    public void dispose() {
        for (Disposable disposable : new Disposable[] { worldShader, shipShader, glowShader, flareShader, screen,
                                                        ship, batch, white, captionFont, nameFont, readoutFont,
                                                        tickFont }) {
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
