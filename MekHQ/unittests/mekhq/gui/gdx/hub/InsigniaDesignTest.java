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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

class InsigniaDesignTest {
    private static final int SIZE = 64;

    @Test
    void everyShapeIsPaintedWithinItsOutline() {
        for (InsigniaDesign.Shape shape : InsigniaDesign.Shape.values()) {
            InsigniaDesign design = new InsigniaDesign(shape, InsigniaDesign.Division.QUARTERLY, 0, 1, null, 2, "",
                  InsigniaDesign.Border.DOUBLE, 3);
            BufferedImage image = InsigniaPainter.paint(design, SIZE);
            assertEquals(SIZE, image.getWidth());
            assertTrue(alpha(image, SIZE / 2, SIZE / 2) > 0, shape + " paints its middle");
            assertEquals(0, alpha(image, 0, 0), shape + " leaves its corner clear");
        }
    }

    @Test
    void everyDivisionAndBorderPaintsItsOwnInsignia() {
        InsigniaDesign base = new InsigniaDesign(InsigniaDesign.Shape.SHIELD, InsigniaDesign.Division.PLAIN, 0, 1,
              null, 2, "", InsigniaDesign.Border.NONE, 3);
        assertAllDiffer(base, InsigniaDesign.Division.values(), base::withDivision);
        assertAllDiffer(base, InsigniaDesign.Border.values(), base::withBorder);
    }

    private static <T> void assertAllDiffer(InsigniaDesign base, T[] choices,
          Function<T, InsigniaDesign> with) {
        Set<String> seen = new HashSet<>();
        for (T choice : choices) {
            BufferedImage image = InsigniaPainter.paint(with.apply(choice), SIZE);
            assertEquals(0, alpha(image, 0, 0), choice + " leaves the corner clear");
            assertTrue(seen.add(Arrays.toString(image.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE))),
                  choice + " looks like another");
        }
    }

    @Test
    void everyEmblemLoads() {
        List<String> emblems = InsigniaDesign.emblems();
        assertFalse(emblems.isEmpty());
        for (String emblem : emblems) {
            assertNotNull(InsigniaPainter.mask(emblem), emblem);
        }
    }

    @Test
    void anEmblemIsPaintedOverTheField() {
        String emblem = InsigniaDesign.emblems().get(0);
        InsigniaDesign plain = new InsigniaDesign(InsigniaDesign.Shape.PATCH, InsigniaDesign.Division.PLAIN, 0, 0,
              null, 1, "", InsigniaDesign.Border.NONE, 0);
        BufferedImage without = InsigniaPainter.paint(plain, SIZE);
        BufferedImage with = InsigniaPainter.paint(plain.withEmblem(emblem), SIZE);
        boolean differs = false;
        for (int y = 0; y < SIZE && !differs; y++) {
            for (int x = 0; x < SIZE && !differs; x++) {
                differs = without.getRGB(x, y) != with.getRGB(x, y);
            }
        }
        assertTrue(differs);
    }

    @Test
    void rolledDesignsAreWhole() {
        Random random = new Random(7);
        for (int i = 0; i < 50; i++) {
            InsigniaDesign design = InsigniaDesign.random(random);
            assertNotEquals(InsigniaDesign.Border.NONE, design.border());
            assertTrue(design.field() >= 0 && design.field() < InsigniaDesign.PALETTE.size());
            assertTrue(design.emblem() == null || InsigniaDesign.emblems().contains(design.emblem()));
        }
    }

    @Test
    void aMonogramIsKeptShortAndTakesTheEmblemsPlace() {
        InsigniaDesign design = new InsigniaDesign(InsigniaDesign.Shape.SHIELD, InsigniaDesign.Division.PLAIN, 0,
              0, InsigniaDesign.emblems().get(0), 1, " abcd ", InsigniaDesign.Border.THIN, -1);
        assertEquals(InsigniaDesign.MONOGRAM_LENGTH, design.monogram().length());
        assertEquals(InsigniaDesign.PALETTE.size() - 1, design.borderColour());
        assertTrue(design.lettered());
        assertTrue(design.withEmblem(InsigniaDesign.emblems().get(1)).monogram().isEmpty());
    }

    private static int alpha(BufferedImage image, int x, int y) {
        return image.getRGB(x, y) >>> 24;
    }
}
