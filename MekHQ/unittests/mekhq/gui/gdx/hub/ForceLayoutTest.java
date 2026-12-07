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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.badlogic.gdx.math.Rectangle;
import megamek.client.ratgenerator.ForceDescriptor;
import megamek.client.ui.clientGUI.boardview.gpu.GpuMeepleTable;
import megamek.common.board.Coords;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ForceLayoutTest {
    private static ForceRoster battalion;
    private static ForceLayout layout;

    @BeforeAll
    static void roll() {
        ForceChoices.Menu menu = ForceChoices.menu("MERC", 3052, null, "5", null);
        battalion = ForceRoster.read(ForceChoices.roll("MERC", 3052, new ForceChoices.Order(menu.unitType(),
              menu.size(), menu.rating(), null, ForceChoices.REGULAR, true)), "Cobalt Cavaliers", new IdentityHashMap<>());
        layout = new ForceLayout(battalion, 1.5f);
    }

    @Test
    void everyUnitStandsOnItsOwnHex() {
        Set<Coords> taken = new HashSet<>();
        for (ForceRoster.Node unit : battalion.units()) {
            Coords hex = layout.hex(unit);
            assertNotNull(hex, unit.name);
            assertTrue(taken.add(hex), () -> "two units on " + hex);
        }
    }

    @Test
    void formationsKeepApart() {
        List<ForceRoster.Node> companies = battalion.root.children.stream().filter(ForceLayout::formation).toList();
        assertTrue(companies.size() >= 3);
        for (int i = 0; i < companies.size(); i++) {
            Rectangle one = layout.world(companies.get(i));
            assertNotNull(one);
            for (int j = i + 1; j < companies.size(); j++) {
                assertFalse(one.overlaps(layout.world(companies.get(j))), companies.get(i).name);
            }
            for (ForceRoster.Node lance : companies.get(i).children) {
                if (ForceLayout.formation(lance)) {
                    assertTrue(holds(one, layout.world(lance)), lance.name);
                }
            }
        }
    }

    @Test
    void aLargeForceLeavesItsNamesRoomBetweenLines() {
        List<ForceDescriptor> parts = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            parts.add(rollBattalion());
        }
        ForceRoster army = ForceRoster.read(ForceChoices.gather(parts), "Army", new IdentityHashMap<>(), true);
        ForceLayout wide = new ForceLayout(army, 1.1f);
        List<Rectangle> blocks = army.root.children.stream().map(wide::world).toList();
        int stacked = 0;
        for (Rectangle upper : blocks) {
            for (Rectangle lower : blocks) {
                boolean under = lower.y + lower.height <= upper.y && lower.x < upper.x + upper.width
                      && upper.x < lower.x + lower.width;
                if (under) {
                    stacked++;
                    assertTrue(upper.y - (lower.y + lower.height) > 1.5f * GpuMeepleTable.hexHeight());
                }
            }
        }
        assertTrue(stacked > 0);
    }

    @Test
    void theOrderOfBattleOpensTheTopAndTheWayToTheChoice() {
        ForceRoster army = ForceRoster.read(ForceChoices.gather(List.of(rollBattalion(), rollBattalion())), "Army",
              new IdentityHashMap<>(), true);
        ForceRoster.Node root = army.root;
        Map<ForceDescriptor, Boolean> opened = new IdentityHashMap<>();
        ForceRoster.Node first = root.children.getFirst();
        ForceRoster.Node company = first.children.stream().filter(ForceLayout::folds).findFirst().orElseThrow();
        List<ForceRoster.Node> rows = ForceLayout.listed(root, root, opened);
        assertTrue(rows.contains(first));
        assertTrue(rows.contains(company));
        assertFalse(rows.contains(company.children.getFirst()), "a company starts closed");
        assertTrue(rows.stream().noneMatch(ForceRoster.Node::isUnit));

        ForceRoster.Node unit = company.children.getFirst().children.getFirst();
        rows = ForceLayout.listed(root, unit, opened);
        assertTrue(rows.contains(unit.parent));
        assertTrue(rows.containsAll(unit.parent.children));

        opened.put(first.descriptor, false);
        rows = ForceLayout.listed(root, root, opened);
        assertTrue(rows.contains(first));
        assertFalse(rows.contains(company));
        opened.put(company.descriptor, true);
        assertTrue(ForceLayout.open(company, root, opened));
    }

    @Test
    void choosingFromTheOrderOfBattleFramesTheChoice() {
        ForceRoster.Node unit = battalion.units().getLast();
        assertSame(unit.parent, ForceLayout.focus(unit, ForceLayout.framing(unit)));
        ForceRoster.Node company = unit.parent.parent;
        assertSame(company, ForceLayout.focus(company, ForceLayout.framing(company)));
        assertEquals(0, ForceLayout.framing(battalion.root));
    }

    private static ForceDescriptor rollBattalion() {
        ForceChoices.Menu menu = ForceChoices.menu("MERC", 3052, null, "5", null);
        return ForceChoices.roll("MERC", 3052, new ForceChoices.Order(menu.unitType(), menu.size(), menu.rating(),
              null, ForceChoices.REGULAR, true));
    }

    private static boolean holds(Rectangle outer, Rectangle inner) {
        float slack = 1e-3f;
        return inner.x >= outer.x - slack && inner.y >= outer.y - slack
              && inner.x + inner.width <= outer.x + outer.width + slack
              && inner.y + inner.height <= outer.y + outer.height + slack;
    }

    @Test
    void zoomStepsDownTheFirstFormations() {
        List<ForceRoster.Node> chain = ForceLayout.chain(battalion.root);
        assertEquals(List.of("Battalion", "Company", "Lance"), chain.stream().map(node -> node.echelonName).toList());
        assertSame(battalion.root, ForceLayout.focus(battalion.root, 0));
        assertSame(battalion.root.children.getFirst(), ForceLayout.focus(battalion.root, 1));
        assertSame(chain.get(2), ForceLayout.focus(battalion.root, 9));

        ForceRoster.Node unit = battalion.units().getLast();
        assertSame(unit.parent.parent, ForceLayout.focus(unit, 1));
        assertSame(unit.parent, ForceLayout.focus(unit, 2));
    }

    @Test
    void clicksGoInAStepAtATime() {
        ForceRoster.Node root = battalion.root;
        ForceRoster.Node unit = battalion.units().getLast();
        ForceRoster.Node lance = unit.parent;
        ForceRoster.Node company = lance.parent;
        assertSame(company, ForceLayout.clicked(root, root, unit));
        assertSame(lance, ForceLayout.clicked(company, root, unit));
        assertSame(unit, ForceLayout.clicked(lance, root, unit));
        assertSame(unit, ForceLayout.clicked(unit, root, unit));

        ForceRoster.Node sibling = lance.children.getFirst();
        assertSame(unit, ForceLayout.clicked(sibling, lance, unit));
        assertSame(lance, ForceLayout.clicked(sibling, company, unit));
    }

    @Test
    void aLanceHasNothingToZoom() {
        ForceChoices.Menu menu = ForceChoices.menu("MERC", 3052, null, "3", null);
        ForceRoster lance = ForceRoster.read(ForceChoices.roll("MERC", 3052, new ForceChoices.Order(menu.unitType(),
              menu.size(), menu.rating(), null, ForceChoices.REGULAR, true)), "Lance", new IdentityHashMap<>());
        assertEquals(1, ForceLayout.chain(lance.root).size());
        assertEquals(1, ForceLayout.chain(lance.units().getFirst()).size());
        assertNotNull(new ForceLayout(lance, 1.5f).world(lance.root));
    }
}
