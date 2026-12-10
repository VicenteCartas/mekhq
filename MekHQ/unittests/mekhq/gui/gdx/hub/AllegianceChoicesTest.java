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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import megamek.common.universe.Factions2;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.Systems;
import mekhq.gui.gdx.hub.AllegianceChoices.Choice;
import mekhq.gui.gdx.hub.AllegianceChoices.Tab;
import mekhq.gui.model.view.Borders;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AllegianceChoicesTest {
    private static List<PlanetarySystem> systems;

    @BeforeAll
    static void loadUniverse() throws Exception {
        // Factions2 keeps whichever faction directory it was first loaded from; a test before this one may have left
        // it on the small test set, which would leave most of the shipped systems without a known owner.
        Factions2.setInstance(null);
        Factions.setInstance(Factions.loadDefault(false));
        Systems.setInstance(Systems.loadDefault());
        systems = List.copyOf(Systems.getInstance().getSystems().values());
    }

    @AfterAll
    static void releaseUniverse() {
        Factions2.setInstance(null);
        Factions.setInstance(null);
    }

    private static Map<Tab, List<Choice>> on(int year) {
        LocalDate date = LocalDate.of(year, 1, 1);
        return AllegianceChoices.of(Factions.getInstance().getActiveFactions(date),
              Borders.of(systems, new Borders.Realms(), date).stars(), date);
    }

    private static List<String> codes(List<Choice> choices) {
        return choices.stream().map(Choice::code).toList();
    }

    @Test
    void clanInvasionOffersTheGreatPowersThenTheInvadingClans() {
        Map<Tab, List<Choice>> tabs = on(3052);
        List<String> powers = codes(tabs.get(Tab.POWERS));
        for (String code : List.of("FC", "DC", "FWL", "CC", "CS", "CW", "CJF", "CGB")) {
            assertTrue(powers.contains(code), code + " in " + powers);
        }
        // Successor states whose realms had merged hold nothing, and are not offered
        assertFalse(powers.contains("FS"), powers.toString());
        assertFalse(powers.contains("SL"), powers.toString());
        int firstClan = powers.indexOf("CW");
        assertTrue(powers.indexOf("FC") < firstClan && powers.indexOf("CS") < firstClan, powers.toString());
        List<String> clans = codes(tabs.get(Tab.CLANS));
        assertTrue(clans.containsAll(List.of("CW", "CJF", "CGB", "CSJ")), clans.toString());
        assertFalse(clans.contains("BAN"), clans.toString());
    }

    @Test
    void choicesAreNamedAndPlaced() {
        Map<Tab, List<Choice>> tabs = on(3052);
        Choice wolf = tabs.get(Tab.POWERS).stream().filter(choice -> choice.code().equals("CW")).findFirst()
              .orElseThrow();
        assertTrue(wolf.advanced());
        assertEquals(4, wolf.bounds().length);
        // Its occupation zone, not its homeworlds out beyond the Periphery
        assertTrue(Math.hypot(wolf.bounds()[0], wolf.bounds()[3]) < AllegianceChoices.INNER_REACH * 1.5);
        Choice combine = tabs.get(Tab.POWERS).stream().filter(choice -> choice.code().equals("DC")).findFirst()
              .orElseThrow();
        assertFalse(combine.advanced());
        assertTrue(combine.sub().contains("Luthien"), combine.sub());
        Choice league = tabs.get(Tab.POWERS).stream().filter(choice -> choice.code().equals("FWL")).findFirst()
              .orElseThrow();
        assertFalse(league.sub().contains("("), league.sub());
        for (List<Choice> choices : tabs.values()) {
            for (Choice choice : choices) {
                assertFalse(choice.name().isBlank(), choice.code());
                assertFalse(choice.code().equals("MERC"), "The mercenaries are the page's own card");
            }
        }
    }

    @Test
    void successionWarsOfferNoClansAmongThePowers() {
        Map<Tab, List<Choice>> tabs = on(3025);
        List<String> powers = codes(tabs.get(Tab.POWERS));
        assertTrue(powers.containsAll(List.of("FS", "DC", "FWL", "CC", "LA")), powers.toString());
        assertTrue(tabs.get(Tab.POWERS).stream().noneMatch(Choice::advanced), powers.toString());
        assertFalse(tabs.get(Tab.PERIPHERY).isEmpty());
        assertTrue(tabs.get(Tab.OTHER).stream().anyMatch(choice -> choice.code().equals("PIR")),
              codes(tabs.get(Tab.OTHER)).toString());
    }
}
