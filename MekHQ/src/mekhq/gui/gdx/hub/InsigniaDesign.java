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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import jakarta.annotation.Nullable;
import megamek.logging.MMLogger;

/**
 * An insignia as the company step builds it: a shape, its field of one colour or two divided, an emblem or a monogram
 * on it, and a border round it. Colours are indices into {@link #PALETTE}.
 */
record InsigniaDesign(Shape shape, Division division, int field, int second, @Nullable String emblem,
      int emblemColour, String monogram, Border border, int borderColour) {
    private static final MMLogger LOGGER = MMLogger.create(InsigniaDesign.class);

    /** The longest monogram, in characters. */
    static final int MONOGRAM_LENGTH = 3;

    /** The outline an insignia is cut to. */
    enum Shape {
        SHIELD, KITE, ROUNDEL, OVAL, HEX, LOZENGE, PATCH, SQUARE, BANNER, TRIANGLE, PENNANT, SWALLOWTAIL
    }

    /** How the field is split between its two colours. */
    enum Division {
        PLAIN, PALE, FESS, BEND, BEND_SINISTER, QUARTERLY, SALTIRE, CHEVRON, CHIEF, PALY, BARRY, CHECKY
    }

    /** The line round the edge. */
    enum Border {
        NONE, HAIRLINE, THIN, THICK, HEAVY, DOUBLE, TRIPLE, INLAY, RIMMED, TWO_TONE, STITCHED, STUDDED
    }

    /** A colour an insignia can be painted in, as 0xRRGGBB. */
    record Hue(String name, int rgb) {
        /** How light it looks, 0 to 1. */
        float light() {
            return (0.2126f * (rgb >> 16 & 0xFF) + 0.7152f * (rgb >> 8 & 0xFF) + 0.0722f * (rgb & 0xFF)) / 255;
        }
    }

    static final List<Hue> PALETTE = List.of(new Hue("ink", 0x181C1E), new Hue("bone", 0xE8E2D0),
          new Hue("steel", 0x96A0A5), new Hue("gunmetal", 0x40484E), new Hue("blood", 0x9E2024),
          new Hue("signal", 0xE26E24), new Hue("gold", 0xD6A83A), new Hue("olive", 0x686E3C),
          new Hue("forest", 0x265238), new Hue("navy", 0x1E3460), new Hue("sky", 0x6096C8),
          new Hue("teal", 0x1E8280), new Hue("plum", 0x603060));

    /** Where the emblems are, beside this class, and the list of them in the order they are offered. */
    static final String FOLDER = "insignia/";
    private static final String INDEX = FOLDER + "emblems.txt";
    private static @Nullable List<String> emblems;

    InsigniaDesign {
        monogram = monogram.strip();
        if (monogram.length() > MONOGRAM_LENGTH) {
            monogram = monogram.substring(0, MONOGRAM_LENGTH);
        }
        field = Math.floorMod(field, PALETTE.size());
        second = Math.floorMod(second, PALETTE.size());
        emblemColour = Math.floorMod(emblemColour, PALETTE.size());
        borderColour = Math.floorMod(borderColour, PALETTE.size());
    }

    /** The emblems there are to choose from, by name. */
    static synchronized List<String> emblems() {
        if (emblems == null) {
            List<String> names = new ArrayList<>();
            try (InputStream in = InsigniaDesign.class.getResourceAsStream(INDEX)) {
                if (in != null) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                    for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                        if (!line.isBlank()) {
                            names.add(line.strip());
                        }
                    }
                }
            } catch (IOException ex) {
                LOGGER.warn("Could not read the insignia emblems: {}", ex.getMessage());
            }
            emblems = List.copyOf(names);
        }
        return emblems;
    }

    /** An insignia rolled at random, its colours chosen to stand apart. */
    static InsigniaDesign random(Random random) {
        Shape[] shapes = Shape.values();
        Division[] divisions = Division.values();
        Border[] borders = Border.values();
        int field = random.nextInt(PALETTE.size());
        int second = apart(random, field, 0.12f);
        int emblemColour = apart(random, field, 0.35f);
        int borderColour = random.nextBoolean() ? emblemColour : apart(random, field, 0.25f);
        List<String> names = emblems();
        return new InsigniaDesign(shapes[random.nextInt(shapes.length)],
              random.nextInt(3) == 0 ? Division.PLAIN : divisions[1 + random.nextInt(divisions.length - 1)], field,
              second, names.isEmpty() ? null : names.get(random.nextInt(names.size())), emblemColour, "",
              borders[1 + random.nextInt(borders.length - 1)], borderColour);
    }

    /** A colour other than {@code from}, at least {@code contrast} lighter or darker when one is. */
    private static int apart(Random random, int from, float contrast) {
        float light = PALETTE.get(from).light();
        List<Integer> far = new ArrayList<>();
        for (int i = 0; i < PALETTE.size(); i++) {
            if (i != from && Math.abs(PALETTE.get(i).light() - light) >= contrast) {
                far.add(i);
            }
        }
        if (far.isEmpty()) {
            return Math.floorMod(from + 1 + random.nextInt(PALETTE.size() - 1), PALETTE.size());
        }
        return far.get(random.nextInt(far.size()));
    }

    /** Whether a monogram is shown in place of the emblem. */
    boolean lettered() {
        return !monogram.isEmpty();
    }

    InsigniaDesign withShape(Shape to) {
        return new InsigniaDesign(to, division, field, second, emblem, emblemColour, monogram, border, borderColour);
    }

    InsigniaDesign withDivision(Division to) {
        return new InsigniaDesign(shape, to, field, second, emblem, emblemColour, monogram, border, borderColour);
    }

    InsigniaDesign withField(int to) {
        return new InsigniaDesign(shape, division, to, second, emblem, emblemColour, monogram, border, borderColour);
    }

    InsigniaDesign withSecond(int to) {
        return new InsigniaDesign(shape, division, field, to, emblem, emblemColour, monogram, border, borderColour);
    }

    /** With the emblem {@code to}, or none, in place of any monogram. */
    InsigniaDesign withEmblem(@Nullable String to) {
        return new InsigniaDesign(shape, division, field, second, to, emblemColour, "", border, borderColour);
    }

    InsigniaDesign withEmblemColour(int to) {
        return new InsigniaDesign(shape, division, field, second, emblem, to, monogram, border, borderColour);
    }

    InsigniaDesign withMonogram(String to) {
        return new InsigniaDesign(shape, division, field, second, emblem, emblemColour, to, border, borderColour);
    }

    InsigniaDesign withBorder(Border to) {
        return new InsigniaDesign(shape, division, field, second, emblem, emblemColour, monogram, to, borderColour);
    }

    InsigniaDesign withBorderColour(int to) {
        return new InsigniaDesign(shape, division, field, second, emblem, emblemColour, monogram, border, to);
    }
}
