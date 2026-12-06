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

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import megamek.client.ratgenerator.RATGenerator;
import mekhq.campaign.universe.Faction;
import mekhq.gui.model.view.StarMap;

/**
 * The factions a new campaign can swear to on a date, sorted into the allegiance page's tabs. A faction is offered
 * when it is playable and holds systems on the date, as the map shows them; pirates, who hold none, are offered all
 * the same. The mercenaries are not: they are the page's own card.
 */
final class AllegianceChoices {
    /** How far from Terra, in light years, a Clan's holdings count as an invasion of the Inner Sphere. */
    static final double INNER_REACH = 700;

    /** The page's tabs, in order. */
    enum Tab {
        POWERS("powers"), CLANS("clans"), PERIPHERY("periphery"), OTHER("other");

        private final String key;

        Tab(String key) {
            this.key = key;
        }

        String title() {
            return getText("NewCampaign.allegiance.tab." + key);
        }
    }

    /**
     * A faction offered.
     *
     * @param code     its short name
     * @param name     its name on the date
     * @param sub      the line under its name: its capital, or what it is
     * @param advanced whether it is one for experienced commanders: the Clans and the pirates
     * @param logo     its emblem's file
     * @param rgb      its colour on the map, 0xRRGGBB
     * @param systems  how many systems it holds
     * @param bounds   the area its systems span, west, south, east and north in light years; within reach of Terra
     *                 when it holds any there; empty when it holds none
     */
    record Choice(String code, String name, String sub, boolean advanced, File logo, int rgb, int systems,
          double[] bounds) {
    }

    private AllegianceChoices() {
    }

    /** The factions among {@code active} a campaign starting on {@code date} can swear to, the map's {@code stars}. */
    static Map<Tab, List<Choice>> of(Collection<Faction> active, List<StarMap.Star> stars, LocalDate date) {
        Map<String, List<StarMap.Star>> held = new HashMap<>();
        for (StarMap.Star star : stars) {
            if (!star.code().isEmpty()) {
                held.computeIfAbsent(star.code(), code -> new ArrayList<>()).add(star);
            }
        }
        Map<String, StarMap.Star> byId = new HashMap<>();
        for (StarMap.Star star : stars) {
            byId.put(star.id(), star);
        }
        Map<Tab, List<Choice>> tabs = new EnumMap<>(Tab.class);
        for (Tab tab : Tab.values()) {
            tabs.put(tab, new ArrayList<>());
        }
        for (Faction faction : active) {
            if (!faction.isPlayable() || faction.isMercenary()) {
                continue;
            }
            List<StarMap.Star> own = held.getOrDefault(faction.getShortName(), List.of());
            if (own.isEmpty() && !faction.isPirate()) {
                continue;
            }
            List<StarMap.Star> near = own.stream().filter(star -> Math.hypot(star.x(), star.y()) <= INNER_REACH)
                  .toList();
            boolean invading = faction.isClan() && near.size() > own.size() - near.size();
            Choice choice = new Choice(faction.getShortName(), faction.getFullName(date.getYear()),
                  sub(faction, own, invading, byId, date), faction.isClan() || faction.isPirate(),
                  RATGenerator.getFactionLogoFile(date.getYear(), faction.getShortName()),
                  own.isEmpty() ? faction.getColor().getRGB() & 0xFFFFFF : own.get(0).rgb(), own.size(),
                  bounds(near.isEmpty() ? own : near));
            if (faction.isClan() && !faction.isPirate()) {
                tabs.get(Tab.CLANS).add(choice);
                if (invading) {
                    tabs.get(Tab.POWERS).add(choice);
                }
            } else if (faction.isMajorOrSuperPower()) {
                tabs.get(Tab.POWERS).add(choice);
            } else if (faction.isPeriphery() && !faction.isPirate()) {
                tabs.get(Tab.PERIPHERY).add(choice);
            } else {
                tabs.get(Tab.OTHER).add(choice);
            }
        }
        // The Inner Sphere's powers before the Clans invading it, the largest first
        Comparator<Choice> largest = Comparator.comparingInt(Choice::systems).reversed()
              .thenComparing(Choice::name);
        tabs.get(Tab.POWERS).sort(Comparator.comparing(Choice::advanced).thenComparing(largest));
        for (Tab tab : List.of(Tab.CLANS, Tab.PERIPHERY, Tab.OTHER)) {
            tabs.get(tab).sort(largest);
        }
        return tabs;
    }

    private static String sub(Faction faction, List<StarMap.Star> own, boolean invading,
          Map<String, StarMap.Star> byId, LocalDate date) {
        if (faction.isClan() && !faction.isPirate()) {
            return getText(invading ? "NewCampaign.allegiance.invading" : "NewCampaign.allegiance.homeworlds");
        }
        for (StarMap.Star star : own) {
            if (star.capital() == 3) {
                return getFormattedText("NewCampaign.allegiance.capital", plain(star.name()));
            }
        }
        if (faction.isPirate()) {
            return getText("NewCampaign.allegiance.pirates");
        }
        String start = faction.getStartingPlanet(date);
        StarMap.Star home = start == null ? null : byId.get(start);
        return home == null ? "" : getFormattedText("NewCampaign.allegiance.capital", plain(home.name()));
    }

    /** A system's name without the owner some carry to tell them from their namesakes, as "Atreus (FWL)" does. */
    private static String plain(String name) {
        return name.replaceFirst("\\s*\\([^)]*\\)$", "");
    }

    private static double[] bounds(List<StarMap.Star> stars) {
        if (stars.isEmpty()) {
            return new double[0];
        }
        double[] bounds = { Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE };
        for (StarMap.Star star : stars) {
            bounds[0] = Math.min(bounds[0], star.x());
            bounds[1] = Math.min(bounds[1], star.y());
            bounds[2] = Math.max(bounds[2], star.x());
            bounds[3] = Math.max(bounds[3], star.y());
        }
        return bounds;
    }
}
