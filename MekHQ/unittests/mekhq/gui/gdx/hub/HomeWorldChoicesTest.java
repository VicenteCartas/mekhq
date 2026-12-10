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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import megamek.common.universe.Factions2;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.Systems;
import mekhq.gui.gdx.hub.HomeWorldChoices.World;
import mekhq.gui.model.view.Borders;
import mekhq.gui.model.view.StarMap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class HomeWorldChoicesTest {
    private static final LocalDate DATE = LocalDate.of(3052, 1, 1);
    private static List<StarMap.Star> stars;

    @BeforeAll
    static void loadUniverse() throws Exception {
        // Factions2 keeps whichever faction directory it was first loaded from; a test before this one may have left
        // it on the small test set, which would leave most of the shipped systems without a known owner.
        Factions2.setInstance(null);
        Factions.setInstance(Factions.loadDefault(false));
        Systems.setInstance(Systems.loadDefault());
        List<PlanetarySystem> systems = List.copyOf(Systems.getInstance().getSystems().values());
        stars = Borders.of(systems, new Borders.Realms(), DATE).stars();
    }

    @AfterAll
    static void releaseUniverse() {
        Factions2.setInstance(null);
        Factions.setInstance(null);
    }

    private static List<String> names(List<World> worlds) {
        return worlds.stream().map(World::name).toList();
    }

    @Test
    void mercenariesAreOfferedTheNamedHiringHallsFirstTheGreatestFirst() {
        List<World> worlds = HomeWorldChoices.suggested(null, stars, DATE);
        List<String> names = names(worlds);
        assertEquals(List.of("Outreach", "Galatea"), names.subList(0, 2), names.toString());
        assertTrue(names.containsAll(List.of("Solaris", "Westerhand", "Herotitus", "Astrokaszy")),
              names.toString());
        for (int i = 1; i < worlds.size(); i++) {
            assertTrue(worlds.get(i - 1).hall() >= worlds.get(i).hall(), names.toString());
        }
    }

    @Test
    void aFactionIsOfferedItsCapitalFirst() {
        List<World> worlds = HomeWorldChoices.suggested(Factions.getInstance().getFaction("DC"), stars, DATE);
        assertEquals("Luthien", worlds.get(0).name(), names(worlds).toString());
        assertEquals(3, worlds.get(0).capital());
        assertTrue(worlds.size() > 1, names(worlds).toString());
    }

    @Test
    void aFactionIsOfferedTheHallsTheMapShowsInItsTerritory() {
        List<World> worlds = HomeWorldChoices.suggested(Factions.getInstance().getFaction("TC"), stars, DATE);
        List<String> names = names(worlds);
        assertEquals("Taurus", names.get(0), names.toString());
        assertTrue(names.contains("New Vandenburg"), names.toString());
    }

    @Test
    void aWorldIsDescribed() {
        World outreach = HomeWorldChoices.suggested(null, stars, DATE).get(0);
        assertEquals(4, outreach.hall());
        assertTrue(outreach.people() > 0);
        assertNotNull(outreach.icon());
        assertTrue(outreach.icon().file().isFile(), outreach.icon().file().getPath());
        assertTrue(outreach.owner().contains("Federated"), outreach.owner());
    }
}
