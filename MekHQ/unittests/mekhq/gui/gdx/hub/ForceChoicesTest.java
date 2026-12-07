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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.IdentityHashMap;
import java.util.List;

import megamek.client.ratgenerator.ForceDescriptor;
import megamek.common.units.UnitType;
import org.junit.jupiter.api.Test;

class ForceChoicesTest {
    private static final int YEAR = 3052;

    @Test
    void factionFallsBackToWhatTheGeneratorKnows() {
        assertEquals("FS", ForceChoices.faction("FS", YEAR));
        assertEquals("MERC", ForceChoices.faction(null, YEAR));
        assertEquals("MERC", ForceChoices.faction("NOT.A.FACTION", YEAR));
    }

    @Test
    void mercenaryMenuOffersMeksByTheCompanyRatedFromWorst() {
        ForceChoices.Menu menu = ForceChoices.menu("MERC", YEAR, null, "4", null);
        assertEquals(ForceChoices.token(UnitType.MEK), menu.unitType());
        assertEquals("4", menu.size());
        assertTrue(menu.sizes().stream().anyMatch(option -> option.name().equals("Lance")));
        assertEquals(List.of("F", "D", "C", "B", "A"),
              menu.ratings().stream().map(ForceChoices.Option::token).toList());
        assertEquals("Best Available", menu.ratings().get(4).description());
        assertNotNull(menu.rating());
    }

    @Test
    void clanMenuNamesItsSizes() {
        ForceChoices.Menu menu = ForceChoices.menu("CW", YEAR, ForceChoices.token(UnitType.MEK), null, null);
        assertTrue(menu.sizes().stream().anyMatch(option -> option.name().equals("Star")), menu.sizes()::toString);
        assertTrue(menu.ratings().stream().anyMatch(option -> option.token().equals("Keshik")));
    }

    @Test
    void rolledCompanyListsItsUnitsAndLeavesThemBehind() {
        ForceChoices.Menu menu = ForceChoices.menu("MERC", YEAR, null, "4", null);
        ForceDescriptor root = ForceChoices.roll("MERC", YEAR, new ForceChoices.Order(menu.unitType(), menu.size(),
              menu.rating(), null, ForceChoices.REGULAR, true));
        var battleValues = new IdentityHashMap<megamek.common.units.Entity, Integer>();
        ForceRoster roster = ForceRoster.read(root, "Wolf's Dragoons", battleValues);
        assertEquals("Wolf's Dragoons", roster.root.name);
        assertTrue(roster.units().size() >= 12, () -> "units " + roster.units().size());
        assertEquals(roster.units().size(), roster.combatUnits);
        assertTrue(roster.combatBv > 0);
        assertEquals(ForceRoster.Along.ALL, roster.root.along);

        ForceRoster.Node first = roster.units().get(0);
        ForceChoices.include(first.descriptor, false);
        ForceRoster struck = ForceRoster.read(root, "Wolf's Dragoons", battleValues);
        assertEquals(roster.combatUnits - 1, struck.combatUnits);
        assertEquals(ForceRoster.Along.SOME, struck.root.along);
        assertEquals(ForceRoster.Along.NONE, struck.units().get(0).along);

        ForceChoices.include(first.descriptor, true);
        assertEquals(ForceRoster.Along.ALL, ForceRoster.read(root, "x", battleValues).root.along);
    }

    @Test
    void leavingAWholeLanceBehindLeavesItsFormation() {
        ForceDescriptor root = ForceChoices.roll("MERC", YEAR, new ForceChoices.Order(
              ForceChoices.token(UnitType.MEK), "4", "C", null, ForceChoices.REGULAR, false));
        ForceDescriptor lance = root.getSubForces().get(0);
        for (ForceDescriptor unit : lance.getSubForces()) {
            ForceChoices.include(unit, false);
        }
        assertFalse(lance.isIncluded());
        assertTrue(root.isIncluded());
        ForceChoices.include(lance.getSubForces().get(0), true);
        assertTrue(lance.isIncluded());
    }

    @Test
    void onlyARegimentTakesDavionDetachments() {
        ForceChoices.Menu menu = ForceChoices.menu("FS", YEAR, ForceChoices.token(UnitType.MEK), null, null);
        for (ForceChoices.Option size : menu.sizes()) {
            boolean attaches = ForceChoices.menu("FS", YEAR, menu.unitType(), size.token(), null).attaches();
            assertEquals(size.name().equals("Regiment"), attaches, size.name());
        }
    }

    @Test
    void houseMenuLeavesOutCombinedArmsItOnlyFieldsAsADivision() {
        ForceChoices.Menu menu = ForceChoices.menu("FS", YEAR, null, null, null);
        assertTrue(menu.unitTypes().stream().noneMatch(option -> option.token().equals(ForceChoices.token(null))), menu.unitTypes()::toString);
        assertTrue(menu.mostSizes() >= menu.sizes().size());
    }

    @Test
    void sizesStopAtARegiment() {
        for (Integer unitType : new Integer[] { UnitType.MEK, UnitType.AEROSPACE_FIGHTER, UnitType.TANK }) {
            for (String faction : new String[] { "FS", "CW" }) {
                ForceChoices.Menu menu = ForceChoices.menu(faction, YEAR, ForceChoices.token(unitType), null, null);
                assertFalse(menu.sizes().isEmpty(), faction + " " + unitType);
                assertTrue(menu.sizes().stream().allMatch(option -> ForceChoices.echelon(option.token())
                      <= ForceChoices.LARGEST), () -> faction + " " + unitType + " " + menu.sizes());
            }
        }
    }

    @Test
    void weightsFollowTheKind() {
        assertEquals(4, ForceChoices.weights(ForceChoices.token(UnitType.MEK)).size());
        assertEquals(3, ForceChoices.weights(ForceChoices.token(UnitType.AEROSPACE_FIGHTER)).size());
        assertTrue(ForceChoices.weights(ForceChoices.token(UnitType.VTOL)).isEmpty());
        assertTrue(ForceChoices.weights(ForceChoices.token(UnitType.INFANTRY)).isEmpty());
    }

    @Test
    void formationsRolledApartGatherIntoOneForce() {
        ForceChoices.Order lance = new ForceChoices.Order(ForceChoices.token(UnitType.MEK), "3", "C", null,
              ForceChoices.REGULAR, false);
        ForceDescriptor first = ForceChoices.roll("MERC", YEAR, lance);
        assertSame(first, ForceChoices.gather(List.of(first)));

        ForceDescriptor second = ForceChoices.roll("MERC", YEAR, lance);
        ForceDescriptor force = ForceChoices.gather(List.of(first, second));
        assertEquals(List.of(first, second), force.getSubForces());
        assertSame(force, second.getParent());
        assertEquals(4, force.getEchelon());

        ForceRoster roster = ForceRoster.read(force, "Cobalt Cavaliers", new IdentityHashMap<>(), true);
        assertTrue(roster.gathered);
        assertNull(roster.root.echelonName);
        assertEquals("Cobalt Cavaliers", roster.root.name);
        assertEquals(2, roster.root.children.size());
        assertNotEquals(roster.root.children.get(0).name, roster.root.children.get(1).name);
        assertEquals(ForceRoster.read(first, "x", new IdentityHashMap<>()).combatUnits
              + ForceRoster.read(second, "x", new IdentityHashMap<>()).combatUnits, roster.combatUnits);

        // Gathered again, a formation answers to the new force alone
        ForceDescriptor third = ForceChoices.roll("MERC", YEAR, lance);
        ForceDescriptor again = ForceChoices.gather(List.of(first, second, third));
        assertSame(again, first.getParent());
        assertEquals(3, again.getSubForces().size());
    }

    @Test
    void rerollKeepsThePilotAndChangesTheDesign() {
        ForceDescriptor root = ForceChoices.roll("MERC", YEAR, new ForceChoices.Order(
              ForceChoices.token(UnitType.MEK), "4", "C", null, ForceChoices.REGULAR, false));
        ForceRoster roster = ForceRoster.read(root, "x", new IdentityHashMap<>());
        ForceRoster.Node slot = roster.units().stream().filter(node -> node.unit.rerollable()).findFirst()
              .orElseThrow();
        String pilot = slot.unit.pilot();
        int changed = ForceChoices.reroll(slot.descriptor);
        ForceRoster after = ForceRoster.read(root, "x", new IdentityHashMap<>());
        ForceRoster.Node again = after.units().stream().filter(node -> node.descriptor == slot.descriptor)
              .findFirst().orElseThrow();
        assertEquals(pilot, again.unit.pilot());
        assertTrue(changed <= 1);
        assertEquals(changed == 1, slot.unit.entity() != again.unit.entity());
    }
}
